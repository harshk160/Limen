package io.github.harshk160.limen.presentation.screens.orderstatus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.payment.PaymentRepository
import io.github.harshk160.limen.core.payment.buildUpiPayUri
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.source.remote.ApiException
import io.github.harshk160.limen.payment.UpiLaunchResult
import io.github.harshk160.limen.payment.UpiLauncher
import io.github.harshk160.limen.payment.parseUpiResponse
import io.github.harshk160.limen.presentation.util.OrderCountdown
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

private fun defaultMonotonicMillisProvider(): () -> Long {
    val startMark = TimeSource.Monotonic.markNow()
    return { startMark.elapsedNow().inWholeMilliseconds }
}

class OrderStatusViewModel(
    private val orderId: String,
    private val orderRepository: OrderRepository,
    private val paymentRepository: PaymentRepository,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val countdownTickMillis: Long = DEFAULT_COUNTDOWN_TICK_MILLIS,
    private val monotonicMillis: () -> Long = defaultMonotonicMillisProvider(),
) : ViewModel() {
    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS: Long = 2_000L
        const val DEFAULT_COUNTDOWN_TICK_MILLIS: Long = 1_000L
        private const val CODE_NOT_FOUND = "NOT_FOUND"
        private const val CODE_INVALID_TRANSITION = "INVALID_TRANSITION"
        private const val CODE_PAYMENT_ATTEMPT_IN_PROGRESS = "PAYMENT_ATTEMPT_IN_PROGRESS"
        private const val CODE_ORDER_NOT_PAYABLE = "ORDER_NOT_PAYABLE"
        private const val CODE_NOT_REPORTED = "NOT_REPORTED"
        private const val CODE_VERIFICATION_DISABLED = "VERIFICATION_DISABLED"
        private const val DEMO_TRANSACTION_REF = "DEMO"
    }

    private val _uiState = MutableStateFlow(OrderStatusUiState(orderId = orderId))
    val uiState: StateFlow<OrderStatusUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var countdownTickerJob: Job? = null
    private var lastPollMonotonicMillis: Long = 0L
    private var hasLoadedInitialPayment: Boolean = false
    private var hasFetchedConfirmedPayment: Boolean = false

    init {
        startPolling()
    }

    /**
     * Polls [OrderRepository.getBuyerOrder] every [pollIntervalMillis] ms while the screen is visible.
     * Intentional MVP shortcut (T7.1 / tech-stack.md section 6); replaced by queue-based notifications in T15.5.
     * Stops automatically once the order reaches a terminal status, returns 404, or the ViewModel clears.
     */
    fun startPolling() {
        val current = _uiState.value
        if (current.isNotFound || current.order?.status?.let(::isTerminalOrderStatus) == true) {
            return
        }
        if (pollingJob?.isActive == true) return

        pollingJob =
            viewModelScope.launch {
                while (isActive) {
                    val shouldContinue = fetchOrder()
                    if (!shouldContinue) {
                        break
                    }
                    delay(pollIntervalMillis)
                }
            }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        stopCountdownTicker()
    }

    fun onUiEvent(event: OrderStatusUiEvent) {
        when (event) {
            OrderStatusUiEvent.CancelRequested -> {
                val state = _uiState.value
                if (!state.canCancel || state.isCancelling) return
                _uiState.update { it.copy(isCancelConfirmationVisible = true) }
            }

            OrderStatusUiEvent.CancelDismissed -> {
                _uiState.update { it.copy(isCancelConfirmationVisible = false) }
            }

            OrderStatusUiEvent.CancelConfirmed -> cancelOrder()

            OrderStatusUiEvent.DismissActionMessage -> {
                _uiState.update { it.copy(actionMessage = null) }
            }

            is OrderStatusUiEvent.PayWithUpi -> startUpiPayment(event.launcher)

            OrderStatusUiEvent.DismissNoUpiAppDialog -> {
                _uiState.update { it.copy(noUpiAppAttemptId = null) }
            }

            OrderStatusUiEvent.ConfirmDemoUpiPayment -> submitDemoUpiPayment()

            OrderStatusUiEvent.CheckPaymentStatus -> checkPaymentStatus()

            OrderStatusUiEvent.SelfReportPaymentCompleted -> selfReportPaymentCompleted()

            OrderStatusUiEvent.DidNotPayRequested -> {
                val state = _uiState.value
                if (state.isPaymentActionInFlight || !state.showDidNotPayRecovery) return
                _uiState.update { it.copy(isDidNotPayConfirmationVisible = true) }
            }

            OrderStatusUiEvent.DidNotPayDismissed -> {
                _uiState.update { it.copy(isDidNotPayConfirmationVisible = false) }
            }

            OrderStatusUiEvent.DidNotPayConfirmed -> confirmDidNotPay()

            OrderStatusUiEvent.SimulateBankVerification -> simulateBankVerification()

            OrderStatusUiEvent.DismissPaymentError -> {
                _uiState.update { it.copy(paymentError = null) }
            }
        }
    }

    private suspend fun fetchOrder(): Boolean {
        val previousStatus = _uiState.value.order?.status
        val result = orderRepository.getBuyerOrder(orderId)
        return result.fold(
            onSuccess = { fetched ->
                applyOrderSnapshot(fetched)
                val shouldLoadPayment =
                    !hasLoadedInitialPayment ||
                        fetched.status == OrderStatus.APPROVED ||
                        (fetched.status == OrderStatus.PAYMENT_CONFIRMED && !hasFetchedConfirmedPayment) ||
                        (previousStatus == OrderStatus.APPROVED && isTerminalOrderStatus(fetched.status))

                if (shouldLoadPayment) {
                    hasLoadedInitialPayment = true
                    if (fetched.status == OrderStatus.PAYMENT_CONFIRMED) {
                        hasFetchedConfirmedPayment = true
                    }
                    fetchLatestPayment()
                }

                val terminal = isTerminalOrderStatus(fetched.status)
                if (terminal) {
                    stopCountdownTicker()
                    pollingJob = null
                }
                !terminal
            },
            onFailure = { throwable ->
                val apiError = throwable as? ApiException
                if (apiError != null && (apiError.statusCode == 404 || apiError.code == CODE_NOT_FOUND)) {
                    stopCountdownTicker()
                    pollingJob = null
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isNotFound = true,
                            isServerUnreachable = false,
                            isCancelConfirmationVisible = false,
                            isDidNotPayConfirmationVisible = false,
                            noUpiAppAttemptId = null,
                        )
                    }
                    false
                } else {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isServerUnreachable = true,
                        )
                    }
                    true
                }
            },
        )
    }

    private suspend fun fetchLatestPayment() {
        val paymentResult = paymentRepository.latestPayment(orderId)
        paymentResult.onSuccess { latest ->
            _uiState.update { state ->
                if (latest != null) {
                    val keepDidNotPayDialog =
                        state.isDidNotPayConfirmationVisible &&
                            !latest.requiresAttention &&
                            (latest.status == PaymentStatus.PENDING || latest.status == PaymentStatus.UNKNOWN)
                    state.copy(
                        payment = latest,
                        isDidNotPayConfirmationVisible = keepDidNotPayDialog,
                    )
                } else {
                    state
                }
            }
        }
    }

    private fun applyOrderSnapshot(fetched: OrderDto) {
        lastPollMonotonicMillis = monotonicMillis()
        val visibleOtp =
            if (fetched.status == OrderStatus.READY && !fetched.otp.isNullOrBlank()) {
                fetched.otp
            } else {
                null
            }
        // Strip OTP from the stored OrderDto so OrderDto.toString() can never expose it.
        val sanitizedOrder = fetched.copy(otp = null)
        val remainingMillis = OrderCountdown.remainingMillisForOrder(sanitizedOrder, localElapsedSincePollMillis = 0L)
        val countdown = remainingMillis?.let(OrderCountdown::formatMmSs)

        _uiState.update { state ->
            state.copy(
                isLoading = false,
                order = sanitizedOrder,
                pickupOtp = visibleOtp,
                countdownText = countdown,
                remainingCountdownMillis = remainingMillis,
                isServerUnreachable = false,
                isNotFound = false,
                isCancelConfirmationVisible =
                if (sanitizedOrder.status == OrderStatus.CREATED || sanitizedOrder.status == OrderStatus.APPROVED) {
                    state.isCancelConfirmationVisible
                } else {
                    false
                },
                isDidNotPayConfirmationVisible =
                if (sanitizedOrder.status == OrderStatus.APPROVED) {
                    state.isDidNotPayConfirmationVisible
                } else {
                    false
                },
            )
        }

        if (OrderCountdown.deadlineForOrder(sanitizedOrder) != null && !isTerminalOrderStatus(sanitizedOrder.status)) {
            ensureCountdownTickerRunning()
        } else {
            stopCountdownTicker()
        }
    }

    private fun ensureCountdownTickerRunning() {
        if (countdownTickerJob?.isActive == true) return
        countdownTickerJob =
            viewModelScope.launch {
                while (isActive) {
                    delay(countdownTickMillis)
                    val order = _uiState.value.order
                    if (order == null || OrderCountdown.deadlineForOrder(order) == null) {
                        break
                    }
                    val elapsed = (monotonicMillis() - lastPollMonotonicMillis).coerceAtLeast(0L)
                    val remaining = OrderCountdown.remainingMillisForOrder(order, localElapsedSincePollMillis = elapsed)
                    val formatted = remaining?.let(OrderCountdown::formatMmSs)
                    _uiState.update {
                        it.copy(
                            countdownText = formatted,
                            remainingCountdownMillis = remaining,
                        )
                    }
                }
            }
    }

    private fun stopCountdownTicker() {
        countdownTickerJob?.cancel()
        countdownTickerJob = null
    }

    private fun startUpiPayment(launcher: UpiLauncher?) {
        val current = _uiState.value
        if (current.isPaymentActionInFlight || !current.isPayWithUpiEnabled) return

        _uiState.update {
            it.copy(
                isPaymentActionInFlight = true,
                paymentError = null,
                noUpiAppAttemptId = null,
                isDidNotPayConfirmationVisible = false,
            )
        }

        viewModelScope.launch {
            val result = paymentRepository.createPayment(orderId)
            result.fold(
                onSuccess = { created ->
                    _uiState.update { it.copy(payment = created.payment) }
                    val instructions = created.instructions
                    val uri =
                        buildUpiPayUri(
                            payeeUpiId = instructions.payeeUpiId,
                            payeeName = instructions.payeeName,
                            amount = instructions.amount,
                            note = instructions.transactionNote,
                        )

                    if (launcher == null) {
                        _uiState.update {
                            it.copy(
                                isPaymentActionInFlight = false,
                                noUpiAppAttemptId = instructions.attemptId,
                            )
                        }
                    } else {
                        launcher.launch(uri) { launchResult ->
                            handleUpiLaunchResult(instructions.attemptId, launchResult)
                        }
                    }
                },
                onFailure = { throwable ->
                    handlePaymentError(throwable)
                },
            )
        }
    }

    private fun handleUpiLaunchResult(
        attemptId: String,
        launchResult: UpiLaunchResult,
    ) {
        when (launchResult) {
            UpiLaunchResult.NoUpiApp -> {
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        noUpiAppAttemptId = attemptId,
                    )
                }
            }

            is UpiLaunchResult.Returned -> {
                val parsed = parseUpiResponse(launchResult.activityOk, launchResult.response)
                viewModelScope.launch {
                    submitPaymentReport(
                        attemptId = attemptId,
                        request =
                        ReportPaymentRequest(
                            result = parsed.result,
                            upiTransactionRef = parsed.transactionRef,
                            responseNote = null,
                        ),
                    )
                }
            }
        }
    }

    private fun submitDemoUpiPayment() {
        val current = _uiState.value
        if (current.isPaymentActionInFlight) return
        val attemptId = current.noUpiAppAttemptId ?: current.payment?.id ?: return

        _uiState.update {
            it.copy(
                isPaymentActionInFlight = true,
                noUpiAppAttemptId = null,
                paymentError = null,
            )
        }

        viewModelScope.launch {
            submitPaymentReport(
                attemptId = attemptId,
                request =
                ReportPaymentRequest(
                    result = ReportedUpiResult.SUCCESS,
                    upiTransactionRef = DEMO_TRANSACTION_REF,
                    responseNote = null,
                ),
            )
        }
    }

    private fun selfReportPaymentCompleted() {
        val current = _uiState.value
        if (current.isPaymentActionInFlight) return
        val currentPayment = current.payment ?: return
        if (
            currentPayment.status != PaymentStatus.PENDING &&
            currentPayment.status != PaymentStatus.UNKNOWN
        ) {
            return
        }

        _uiState.update {
            it.copy(
                isPaymentActionInFlight = true,
                isDidNotPayConfirmationVisible = false,
                paymentError = null,
            )
        }

        viewModelScope.launch {
            submitPaymentReport(
                attemptId = currentPayment.id,
                request =
                ReportPaymentRequest(
                    result = ReportedUpiResult.SUCCESS,
                    upiTransactionRef = null,
                    responseNote = null,
                ),
            )
        }
    }

    private fun confirmDidNotPay() {
        val current = _uiState.value
        if (current.isPaymentActionInFlight) return
        val currentPayment = current.payment ?: return
        if (
            currentPayment.requiresAttention ||
            (currentPayment.status != PaymentStatus.PENDING && currentPayment.status != PaymentStatus.UNKNOWN)
        ) {
            _uiState.update { it.copy(isDidNotPayConfirmationVisible = false) }
            return
        }

        _uiState.update {
            it.copy(
                isPaymentActionInFlight = true,
                isDidNotPayConfirmationVisible = false,
                paymentError = null,
            )
        }

        viewModelScope.launch {
            submitPaymentReport(
                attemptId = currentPayment.id,
                request =
                ReportPaymentRequest(
                    result = ReportedUpiResult.FAILURE,
                    upiTransactionRef = null,
                    responseNote = null,
                ),
            )
        }
    }

    private suspend fun submitPaymentReport(
        attemptId: String,
        request: ReportPaymentRequest,
    ) {
        val result = paymentRepository.reportPayment(attemptId, request)
        result.fold(
            onSuccess = { updatedPayment ->
                _uiState.update {
                    it.copy(
                        payment = updatedPayment,
                        isPaymentActionInFlight = false,
                        paymentError = null,
                    )
                }
                if (updatedPayment.requiresAttention) {
                    val shouldContinue = fetchOrder()
                    if (!shouldContinue) {
                        stopPolling()
                    }
                }
            },
            onFailure = { throwable ->
                handlePaymentError(throwable)
            },
        )
    }

    private fun checkPaymentStatus() {
        val current = _uiState.value
        if (current.isPaymentActionInFlight) return

        _uiState.update {
            it.copy(
                isPaymentActionInFlight = true,
                paymentError = null,
            )
        }

        viewModelScope.launch {
            val shouldContinue = fetchOrder()
            fetchLatestPayment()
            if (!shouldContinue) {
                stopPolling()
            }
            _uiState.update { it.copy(isPaymentActionInFlight = false) }
        }
    }

    private fun simulateBankVerification() {
        val current = _uiState.value
        if (current.isPaymentActionInFlight) return
        val attemptId = current.payment?.id ?: return

        _uiState.update {
            it.copy(
                isPaymentActionInFlight = true,
                paymentError = null,
            )
        }

        viewModelScope.launch {
            val result = paymentRepository.verifyPayment(attemptId)
            result.fold(
                onSuccess = { verifiedPayment ->
                    _uiState.update {
                        it.copy(
                            payment = verifiedPayment,
                            isPaymentActionInFlight = false,
                            paymentError = null,
                        )
                    }
                    val shouldContinue = fetchOrder()
                    if (!shouldContinue) {
                        stopPolling()
                    }
                },
                onFailure = { throwable ->
                    handlePaymentError(throwable)
                },
            )
        }
    }

    private suspend fun handlePaymentError(throwable: Throwable) {
        val apiError = throwable as? ApiException
        when {
            apiError?.code == CODE_PAYMENT_ATTEMPT_IN_PROGRESS -> {
                fetchLatestPayment()
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        paymentError = PaymentErrorMessage.AttemptInProgress,
                    )
                }
            }

            apiError?.code == CODE_ORDER_NOT_PAYABLE -> {
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        paymentError = PaymentErrorMessage.OrderNotPayable,
                    )
                }
                val shouldContinue = fetchOrder()
                if (!shouldContinue) {
                    stopPolling()
                }
            }

            apiError?.code == CODE_NOT_REPORTED -> {
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        paymentError = PaymentErrorMessage.NotReported,
                    )
                }
            }

            apiError?.code == CODE_VERIFICATION_DISABLED -> {
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        paymentError = PaymentErrorMessage.VerificationDisabled,
                    )
                }
            }

            apiError != null && (apiError.statusCode == 404 || apiError.code == CODE_NOT_FOUND) -> {
                stopPolling()
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        isNotFound = true,
                        isServerUnreachable = false,
                    )
                }
            }

            apiError == null || apiError.code == ApiException.CODE_NETWORK_ERROR -> {
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        paymentError = PaymentErrorMessage.NetworkError,
                    )
                }
            }

            else -> {
                _uiState.update {
                    it.copy(
                        isPaymentActionInFlight = false,
                        paymentError = PaymentErrorMessage.ServerMessage(apiError.message),
                    )
                }
            }
        }
    }

    private fun cancelOrder() {
        val current = _uiState.value
        if (current.isCancelling || !current.canCancel) return

        _uiState.update {
            it.copy(
                isCancelling = true,
                isCancelConfirmationVisible = false,
                actionMessage = null,
            )
        }

        viewModelScope.launch {
            val result = orderRepository.cancelBuyerOrder(orderId)
            result.fold(
                onSuccess = { updatedOrder ->
                    applyOrderSnapshot(updatedOrder)
                    _uiState.update { it.copy(isCancelling = false, actionMessage = null) }
                    if (isTerminalOrderStatus(updatedOrder.status)) {
                        stopPolling()
                    }
                },
                onFailure = { throwable ->
                    val apiError = throwable as? ApiException
                    when {
                        apiError?.code == CODE_INVALID_TRANSITION -> {
                            _uiState.update {
                                it.copy(
                                    isCancelling = false,
                                    actionMessage = OrderStatusActionMessage.OrderJustChanged,
                                )
                            }
                            val shouldContinue = fetchOrder()
                            if (!shouldContinue) {
                                stopPolling()
                            }
                        }

                        apiError != null && (apiError.statusCode == 404 || apiError.code == CODE_NOT_FOUND) -> {
                            stopPolling()
                            _uiState.update {
                                it.copy(
                                    isCancelling = false,
                                    isNotFound = true,
                                    isServerUnreachable = false,
                                )
                            }
                        }

                        apiError == null || apiError.code == ApiException.CODE_NETWORK_ERROR -> {
                            _uiState.update {
                                it.copy(
                                    isCancelling = false,
                                    actionMessage = OrderStatusActionMessage.NetworkError,
                                )
                            }
                        }

                        else -> {
                            _uiState.update {
                                it.copy(
                                    isCancelling = false,
                                    actionMessage = OrderStatusActionMessage.ServerMessage(apiError.message),
                                )
                            }
                        }
                    }
                },
            )
        }
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }
}

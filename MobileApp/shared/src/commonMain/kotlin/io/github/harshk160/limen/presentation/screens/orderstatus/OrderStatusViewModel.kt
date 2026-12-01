package io.github.harshk160.limen.presentation.screens.orderstatus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.source.remote.ApiException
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
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val countdownTickMillis: Long = DEFAULT_COUNTDOWN_TICK_MILLIS,
    private val monotonicMillis: () -> Long = defaultMonotonicMillisProvider(),
) : ViewModel() {
    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS: Long = 2_000L
        const val DEFAULT_COUNTDOWN_TICK_MILLIS: Long = 1_000L
        private const val CODE_NOT_FOUND = "NOT_FOUND"
        private const val CODE_INVALID_TRANSITION = "INVALID_TRANSITION"
    }

    private val _uiState = MutableStateFlow(OrderStatusUiState(orderId = orderId))
    val uiState: StateFlow<OrderStatusUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var countdownTickerJob: Job? = null
    private var lastPollMonotonicMillis: Long = 0L

    init {
        startPolling()
    }

    /**
     * Polls [OrderRepository.getBuyerOrder] every [pollIntervalMillis] ms while the screen is visible.
     * Intentional MVP shortcut (T7.1 / tech-stack.md §6); replaced by queue-based notifications in T15.5.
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
        }
    }

    private suspend fun fetchOrder(): Boolean {
        val result = orderRepository.getBuyerOrder(orderId)
        return result.fold(
            onSuccess = { fetched ->
                applyOrderSnapshot(fetched)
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
        val countdown = OrderCountdown.formatForOrder(sanitizedOrder, localElapsedSincePollMillis = 0L)

        _uiState.update { state ->
            state.copy(
                isLoading = false,
                order = sanitizedOrder,
                pickupOtp = visibleOtp,
                countdownText = countdown,
                isServerUnreachable = false,
                isNotFound = false,
                isCancelConfirmationVisible =
                if (sanitizedOrder.status == OrderStatus.CREATED || sanitizedOrder.status == OrderStatus.APPROVED) {
                    state.isCancelConfirmationVisible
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
                    val formatted = OrderCountdown.formatForOrder(order, localElapsedSincePollMillis = elapsed)
                    _uiState.update { it.copy(countdownText = formatted) }
                }
            }
    }

    private fun stopCountdownTicker() {
        countdownTickerJob?.cancel()
        countdownTickerJob = null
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

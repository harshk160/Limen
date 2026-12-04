package io.github.harshk160.limen.presentation.screens.shopdashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.ApiException
import io.github.harshk160.limen.presentation.util.OrderCountdown
import io.github.harshk160.limen.util.alert.NewOrderAlert
import io.github.harshk160.limen.util.alert.NoOpNewOrderAlert
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ShopDashboardViewModel(
    private val authRepository: AuthRepository,
    private val shopRepository: ShopRepository,
    private val orderRepository: OrderRepository,
    private val newOrderAlert: NewOrderAlert = NoOpNewOrderAlert,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val newChipDurationMillis: Long = DEFAULT_NEW_CHIP_DURATION_MILLIS,
    private val settlementPollIntervalMillis: Long = DEFAULT_SETTLEMENT_POLL_INTERVAL_MILLIS,
) : ViewModel() {
    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS: Long = 3_000L
        const val DEFAULT_NEW_CHIP_DURATION_MILLIS: Long = 10_000L
        const val DEFAULT_SETTLEMENT_POLL_INTERVAL_MILLIS: Long = 15_000L
        private const val CODE_INVALID_TRANSITION = "INVALID_TRANSITION"
        private const val CODE_NOT_FOUND = "NOT_FOUND"
        private const val CODE_INVALID_OTP = "INVALID_OTP"
        private const val CODE_OTP_LOCKED = "OTP_LOCKED"
    }

    private val _uiState =
        MutableStateFlow(
            ShopDashboardUiState(
                signedInDisplayName = authRepository.currentSession.value?.displayName.orEmpty(),
            ),
        )
    val uiState: StateFlow<ShopDashboardUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var settlementPollingJob: Job? = null
    private var latestOrders: List<OrderDto> = emptyList()
    private var hasEstablishedBaseline: Boolean = false
    private val seenOrderIds: MutableSet<String> = mutableSetOf()
    private val chipExpiryJobs: MutableMap<String, Job> = mutableMapOf()

    init {
        authRepository.currentSession
            .onEach { session ->
                if (session != null) {
                    _uiState.update { it.copy(signedInDisplayName = session.displayName) }
                }
            }
            .launchIn(viewModelScope)

        startPolling()
    }

    /**
     * Starts polling [OrderRepository.listShopOrders] every [pollIntervalMillis] ms and
     * [OrderRepository.listShopSettlements] every [settlementPollIntervalMillis] ms.
     * Intentional MVP shortcut (T7.1 / tech-stack.md §6); replaced by queue-based push notifications in T15.5.
     */
    fun startPolling() {
        if (pollingJob?.isActive != true) {
            pollingJob =
                viewModelScope.launch {
                    while (isActive) {
                        pollOnce()
                        delay(pollIntervalMillis)
                    }
                }
        }
        if (settlementPollingJob?.isActive != true) {
            settlementPollingJob =
                viewModelScope.launch {
                    while (isActive) {
                        refreshSettlements()
                        delay(settlementPollIntervalMillis)
                    }
                }
        }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        settlementPollingJob?.cancel()
        settlementPollingJob = null
    }

    fun onUiEvent(event: ShopDashboardUiEvent) {
        when (event) {
            is ShopDashboardUiEvent.SelectTab -> {
                _uiState.update { it.copy(selectedTab = event.tab) }
            }

            is ShopDashboardUiEvent.SelectShopStatus -> updateShopStatus(event.status)

            is ShopDashboardUiEvent.ApproveOrder -> {
                runOrderAction(event.orderId, clearNewAlertOnSuccess = true) {
                    orderRepository.approveOrder(event.orderId)
                }
            }

            is ShopDashboardUiEvent.RejectOrder -> {
                runOrderAction(event.orderId, clearNewAlertOnSuccess = true) {
                    orderRepository.rejectOrder(event.orderId)
                }
            }

            is ShopDashboardUiEvent.PrepareOrder -> {
                runOrderAction(event.orderId) { orderRepository.prepareOrder(event.orderId) }
            }

            is ShopDashboardUiEvent.MarkOrderReady -> {
                runOrderAction(event.orderId) { orderRepository.readyOrder(event.orderId) }
            }

            is ShopDashboardUiEvent.RequestCancelOrder -> {
                if (event.orderId !in _uiState.value.busyOrderIds) {
                    _uiState.update { it.copy(pendingCancelOrderId = event.orderId) }
                }
            }

            ShopDashboardUiEvent.DismissCancelOrder -> {
                _uiState.update { it.copy(pendingCancelOrderId = null) }
            }

            ShopDashboardUiEvent.ConfirmCancelOrder -> {
                val orderId = _uiState.value.pendingCancelOrderId ?: return
                _uiState.update { it.copy(pendingCancelOrderId = null) }
                runOrderAction(orderId) { orderRepository.cancelShopOrder(orderId) }
            }

            is ShopDashboardUiEvent.OpenOtpDialog -> openOtpDialog(event.orderId)

            is ShopDashboardUiEvent.OtpInputChanged -> updateOtpInput(event.rawInput)

            ShopDashboardUiEvent.SubmitOtp -> submitOtp()

            ShopDashboardUiEvent.DismissOtpDialog -> dismissOtpDialog()

            ShopDashboardUiEvent.ToggleSound -> {
                _uiState.update { it.copy(isSoundEnabled = !it.isSoundEnabled) }
            }

            is ShopDashboardUiEvent.DismissNewOrderBanner -> {
                _uiState.update { state ->
                    state.copy(
                        newOrderBanners = state.newOrderBanners.filterNot { it.orderId == event.orderId },
                    )
                }
            }

            ShopDashboardUiEvent.ToggleRecentSection -> {
                _uiState.update { it.copy(isRecentExpanded = !it.isRecentExpanded) }
            }

            ShopDashboardUiEvent.DismissStatusError -> {
                _uiState.update { it.copy(statusErrorMessage = null) }
            }

            ShopDashboardUiEvent.DismissActionMessage -> {
                _uiState.update { it.copy(actionMessage = null) }
            }

            ShopDashboardUiEvent.Logout -> {
                stopPolling()
                clearAllChipTimers()
                authRepository.logout()
                _uiState.update { it.copy(otpDialog = null, isLoggedOut = true) }
            }
        }
    }

    fun onLogoutHandled() {
        _uiState.update { it.copy(isLoggedOut = false) }
    }

    private fun openOtpDialog(orderId: String) {
        if (orderId in _uiState.value.busyOrderIds) return
        val order = latestOrders.firstOrNull { it.id == orderId } ?: return
        _uiState.update { state ->
            state.copy(
                otpDialog =
                OtpDialogUiState(
                    orderId = order.id,
                    shortOrderId = OrderCountdown.shortOrderId(order.id),
                    buyerName = order.buyerName,
                ),
            )
        }
    }

    private fun updateOtpInput(rawInput: String) {
        _uiState.update { state ->
            val dialog = state.otpDialog ?: return@update state
            if (dialog.isSubmitting || dialog.isLocked) return@update state
            val sanitized = rawInput.filter(Char::isDigit).take(PICKUP_OTP_LENGTH)
            state.copy(
                otpDialog =
                dialog.copy(
                    otpInput = sanitized,
                    error = null,
                ),
            )
        }
    }

    private fun dismissOtpDialog() {
        _uiState.update { state ->
            val dialog = state.otpDialog ?: return@update state
            if (dialog.isSubmitting) return@update state
            state.copy(otpDialog = null)
        }
    }

    private fun submitOtp() {
        val currentState = _uiState.value
        val dialog = currentState.otpDialog ?: return
        if (!dialog.isSubmitEnabled || dialog.orderId in currentState.busyOrderIds) return

        val otpToSubmit = dialog.otpInput
        _uiState.update { state ->
            val latestDialog = state.otpDialog ?: return@update state
            state.copy(
                busyOrderIds = state.busyOrderIds + dialog.orderId,
                otpDialog = latestDialog.copy(isSubmitting = true, error = null),
            )
        }

        viewModelScope.launch {
            val result = orderRepository.completeOrder(dialog.orderId, otpToSubmit)
            var shouldRepoll = false
            var shouldRefreshSettlements = false

            result.fold(
                onSuccess = { updatedOrder ->
                    applyUpdatedOrderLocally(updatedOrder)
                    _uiState.update { state ->
                        state.copy(
                            busyOrderIds = state.busyOrderIds - dialog.orderId,
                            otpDialog = null,
                            groupedOrders = groupShopOrders(latestOrders),
                        )
                    }
                    shouldRepoll = true
                    shouldRefreshSettlements = true
                },
                onFailure = { throwable ->
                    val apiError = throwable as? ApiException
                    val errorCode = apiError?.code
                    val isLocked = errorCode == CODE_OTP_LOCKED
                    val dialogError =
                        when (errorCode) {
                            CODE_OTP_LOCKED -> OtpDialogError.Locked

                            CODE_INVALID_OTP ->
                                OtpDialogError.ServerMessage(
                                    apiError.message,
                                )

                            else -> {
                                if (errorCode == CODE_INVALID_TRANSITION || errorCode == CODE_NOT_FOUND) {
                                    shouldRepoll = true
                                }
                                OtpDialogError.ServerMessage(
                                    apiError?.message ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE,
                                )
                            }
                        }

                    _uiState.update { state ->
                        val activeDialog = state.otpDialog
                        state.copy(
                            busyOrderIds = state.busyOrderIds - dialog.orderId,
                            otpDialog =
                            activeDialog?.copy(
                                otpInput = "",
                                isSubmitting = false,
                                isLocked = isLocked,
                                error = dialogError,
                            ),
                        )
                    }
                },
            )

            if (shouldRepoll) {
                pollOnce()
            }
            if (shouldRefreshSettlements) {
                refreshSettlements()
            }
        }
    }

    private fun runOrderAction(
        orderId: String,
        clearNewAlertOnSuccess: Boolean = false,
        action: suspend () -> Result<OrderDto>,
    ) {
        if (orderId in _uiState.value.busyOrderIds) return

        _uiState.update { state ->
            state.copy(
                busyOrderIds = state.busyOrderIds + orderId,
                actionMessage = null,
            )
        }

        viewModelScope.launch {
            val result = action()
            var shouldRepoll = false

            result.fold(
                onSuccess = { updatedOrder ->
                    applyUpdatedOrderLocally(updatedOrder)
                    if (clearNewAlertOnSuccess) {
                        clearNewOrderChipTimer(orderId)
                    }
                    _uiState.update { state ->
                        state.copy(
                            busyOrderIds = state.busyOrderIds - orderId,
                            groupedOrders = groupShopOrders(latestOrders),
                            newOrderBanners =
                            if (clearNewAlertOnSuccess) {
                                state.newOrderBanners.filterNot { it.orderId == orderId }
                            } else {
                                state.newOrderBanners
                            },
                            newOrderChipIds =
                            if (clearNewAlertOnSuccess) {
                                state.newOrderChipIds - orderId
                            } else {
                                state.newOrderChipIds
                            },
                        )
                    }
                    shouldRepoll = true
                },
                onFailure = { throwable ->
                    val apiError = throwable as? ApiException
                    val isStaleOrder =
                        apiError?.code == CODE_INVALID_TRANSITION || apiError?.code == CODE_NOT_FOUND
                    val message =
                        if (isStaleOrder) {
                            shouldRepoll = true
                            DashboardMessage.OrderJustChanged
                        } else {
                            DashboardMessage.Text(
                                apiError?.message ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE,
                            )
                        }
                    _uiState.update { state ->
                        state.copy(
                            busyOrderIds = state.busyOrderIds - orderId,
                            actionMessage = message,
                        )
                    }
                },
            )

            if (shouldRepoll) {
                pollOnce()
            }
        }
    }

    private fun applyUpdatedOrderLocally(updatedOrder: OrderDto) {
        val index = latestOrders.indexOfFirst { it.id == updatedOrder.id }
        latestOrders =
            if (index >= 0) {
                latestOrders.toMutableList().apply { set(index, updatedOrder) }
            } else {
                latestOrders + updatedOrder
            }
    }

    private fun handleNewOrderAlerts(orders: List<OrderDto>) {
        val currentCreatedIds =
            orders.asSequence()
                .filter { it.status == OrderStatus.CREATED }
                .map { it.id }
                .toSet()

        if (!hasEstablishedBaseline) {
            hasEstablishedBaseline = true
            seenOrderIds.addAll(orders.map { it.id })
            return
        }

        val newlyCreatedOrders =
            orders.filter { order ->
                order.status == OrderStatus.CREATED && order.id !in seenOrderIds
            }
        seenOrderIds.addAll(orders.map { it.id })

        val expiredChipIds = _uiState.value.newOrderChipIds.filterNot { it in currentCreatedIds }
        expiredChipIds.forEach(::clearNewOrderChipTimer)

        if (newlyCreatedOrders.isEmpty()) {
            _uiState.update { state ->
                state.copy(
                    newOrderBanners = state.newOrderBanners.filter { it.orderId in currentCreatedIds },
                    newOrderChipIds = state.newOrderChipIds.filter { it in currentCreatedIds }.toSet(),
                )
            }
            return
        }

        val addedBanners =
            newlyCreatedOrders.map { order ->
                NewOrderBanner(
                    orderId = order.id,
                    shortOrderId = OrderCountdown.shortOrderId(order.id),
                    buyerName = order.buyerName,
                )
            }
        val addedIds = newlyCreatedOrders.map { it.id }.toSet()

        _uiState.update { state ->
            val retainedBanners =
                state.newOrderBanners.filter { it.orderId in currentCreatedIds && it.orderId !in addedIds }
            val retainedChips = state.newOrderChipIds.filter { it in currentCreatedIds }.toSet()
            state.copy(
                newOrderBanners = retainedBanners + addedBanners,
                newOrderChipIds = retainedChips + addedIds,
            )
        }

        addedIds.forEach(::scheduleNewOrderChipExpiry)

        if (_uiState.value.isSoundEnabled) {
            newOrderAlert.play()
        }
    }

    private fun scheduleNewOrderChipExpiry(orderId: String) {
        chipExpiryJobs[orderId]?.cancel()
        chipExpiryJobs[orderId] =
            viewModelScope.launch {
                delay(newChipDurationMillis)
                chipExpiryJobs.remove(orderId)
                _uiState.update { state ->
                    state.copy(newOrderChipIds = state.newOrderChipIds - orderId)
                }
            }
    }

    private fun clearNewOrderChipTimer(orderId: String) {
        chipExpiryJobs.remove(orderId)?.cancel()
    }

    private fun clearAllChipTimers() {
        chipExpiryJobs.values.forEach { it.cancel() }
        chipExpiryJobs.clear()
    }

    private suspend fun refreshSettlements() {
        orderRepository.listShopSettlements().onSuccess { settlements ->
            _uiState.update { state ->
                state.copy(pendingSettlement = summarizePendingSettlements(settlements))
            }
        }
    }

    private suspend fun pollOnce() {
        if (_uiState.value.shop == null) {
            shopRepository.getMyShop().onSuccess { myShop ->
                _uiState.update { state ->
                    state.copy(
                        shop = myShop,
                        selectedStatus = myShop.status,
                    )
                }
            }
        }

        val ordersResult = orderRepository.listShopOrders()
        ordersResult.fold(
            onSuccess = { orders ->
                latestOrders = orders
                handleNewOrderAlerts(orders)
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        groupedOrders = groupShopOrders(orders),
                        pollRevision = state.pollRevision + 1L,
                        isConnectionLost = false,
                    )
                }
            },
            onFailure = {
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isConnectionLost = true,
                    )
                }
            },
        )
    }

    private fun updateShopStatus(newStatus: ShopStatus) {
        val currentState = _uiState.value
        val currentShop = currentState.shop ?: return
        if (currentState.isStatusUpdating || currentState.selectedStatus == newStatus) return

        _uiState.update {
            it.copy(
                isStatusUpdating = true,
                statusErrorMessage = null,
            )
        }

        viewModelScope.launch {
            val result = shopRepository.updateStatus(currentShop.id, newStatus)
            result.fold(
                onSuccess = { updatedShop ->
                    _uiState.update { state ->
                        state.copy(
                            shop = updatedShop,
                            selectedStatus = updatedShop.status,
                            isStatusUpdating = false,
                            statusErrorMessage = null,
                        )
                    }
                },
                onFailure = { throwable ->
                    val message =
                        (throwable as? ApiException)?.message
                            ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE
                    _uiState.update { state ->
                        state.copy(
                            selectedStatus = currentShop.status,
                            isStatusUpdating = false,
                            statusErrorMessage = message,
                        )
                    }
                },
            )
        }
    }

    override fun onCleared() {
        stopPolling()
        clearAllChipTimers()
        super.onCleared()
    }
}

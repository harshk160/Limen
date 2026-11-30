package io.github.harshk160.limen.presentation.screens.shopdashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.ApiException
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
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
) : ViewModel() {
    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS: Long = 3_000L
        private const val CODE_INVALID_TRANSITION = "INVALID_TRANSITION"
        private const val CODE_NOT_FOUND = "NOT_FOUND"
    }

    private val _uiState =
        MutableStateFlow(
            ShopDashboardUiState(
                signedInDisplayName = authRepository.currentSession.value?.displayName.orEmpty(),
            ),
        )
    val uiState: StateFlow<ShopDashboardUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var latestOrders: List<OrderDto> = emptyList()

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
     * Starts polling [OrderRepository.listShopOrders] every [pollIntervalMillis] ms.
     * Intentional MVP shortcut (T7.1 / tech-stack.md §6); replaced by queue-based push notifications in T15.5.
     */
    fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob =
            viewModelScope.launch {
                while (isActive) {
                    pollOnce()
                    delay(pollIntervalMillis)
                }
            }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun onUiEvent(event: ShopDashboardUiEvent) {
        when (event) {
            is ShopDashboardUiEvent.SelectShopStatus -> updateShopStatus(event.status)

            is ShopDashboardUiEvent.ApproveOrder -> {
                runOrderAction(event.orderId) { orderRepository.approveOrder(event.orderId) }
            }

            is ShopDashboardUiEvent.RejectOrder -> {
                runOrderAction(event.orderId) { orderRepository.rejectOrder(event.orderId) }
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
                authRepository.logout()
                _uiState.update { it.copy(isLoggedOut = true) }
            }
        }
    }

    fun onLogoutHandled() {
        _uiState.update { it.copy(isLoggedOut = false) }
    }

    private fun runOrderAction(
        orderId: String,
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
                    _uiState.update { state ->
                        state.copy(
                            busyOrderIds = state.busyOrderIds - orderId,
                            groupedOrders = groupShopOrders(latestOrders),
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
        super.onCleared()
    }
}

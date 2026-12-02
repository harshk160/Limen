package io.github.harshk160.limen.presentation.screens.myorders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.data.cart.CartReorderNotice
import io.github.harshk160.limen.data.cart.CartStore
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.ApiException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MyOrdersViewModel(
    private val orderRepository: OrderRepository,
    private val shopRepository: ShopRepository,
    private val cartStore: CartStore,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
) : ViewModel() {
    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS: Long = 5_000L
    }

    private val _uiState = MutableStateFlow(MyOrdersUiState())
    val uiState: StateFlow<MyOrdersUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    init {
        startPolling()
    }

    /**
     * Polls [OrderRepository.listBuyerOrders] every [pollIntervalMillis] ms while the screen is visible.
     * Intentional MVP shortcut (T7.1); cancelled when leaving the screen or when the ViewModel clears.
     */
    fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob =
            viewModelScope.launch {
                while (isActive) {
                    fetchOrders()
                    delay(pollIntervalMillis)
                }
            }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun onUiEvent(event: MyOrdersUiEvent) {
        when (event) {
            is MyOrdersUiEvent.OrderAgain -> startReorder(event.order)

            MyOrdersUiEvent.ConfirmReplaceCart -> {
                val pending = _uiState.value.pendingReplaceCart ?: return
                applyReorderToCart(pending)
            }

            MyOrdersUiEvent.DismissReplaceCart -> {
                _uiState.update { it.copy(pendingReplaceCart = null) }
            }

            MyOrdersUiEvent.DismissReorderMessage -> {
                _uiState.update { it.copy(reorderMessage = null) }
            }
        }
    }

    fun onNavigateToCartHandled() {
        _uiState.update { it.copy(navigateToCart = false) }
    }

    private suspend fun fetchOrders() {
        val result = orderRepository.listBuyerOrders()
        result.fold(
            onSuccess = { orders ->
                // Strip OTP from stored OrderDto copies so OrderDto.toString() never exposes it.
                val sanitized = orders.map { it.copy(otp = null) }
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        sections = groupBuyerOrders(sanitized),
                        isServerUnreachable = false,
                    )
                }
            },
            onFailure = {
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isServerUnreachable = true,
                    )
                }
            },
        )
    }

    private fun startReorder(order: OrderDto) {
        if (_uiState.value.reorderingOrderId != null) return

        _uiState.update {
            it.copy(
                reorderingOrderId = order.id,
                reorderMessage = null,
                pendingReplaceCart = null,
            )
        }

        viewModelScope.launch {
            val shopResult = shopRepository.getShop(order.shopId)
            val shop =
                shopResult.getOrElse { throwable ->
                    _uiState.update {
                        it.copy(
                            reorderingOrderId = null,
                            reorderMessage = mapReorderError(throwable),
                        )
                    }
                    return@launch
                }

            val menuResult = shopRepository.getMenu(order.shopId)
            val menu =
                menuResult.getOrElse { throwable ->
                    _uiState.update {
                        it.copy(
                            reorderingOrderId = null,
                            reorderMessage = mapReorderError(throwable),
                        )
                    }
                    return@launch
                }

            when (val reorderResult = buildReorder(order = order, menu = menu, shopStatus = shop.status)) {
                ReorderResult.NotAccepting -> {
                    _uiState.update {
                        it.copy(
                            reorderingOrderId = null,
                            reorderMessage = MyOrdersReorderMessage.ShopNotAccepting,
                        )
                    }
                }

                ReorderResult.NothingAvailable -> {
                    _uiState.update {
                        it.copy(
                            reorderingOrderId = null,
                            reorderMessage = MyOrdersReorderMessage.NothingAvailable,
                        )
                    }
                }

                is ReorderResult.Ready -> {
                    val readyWithCurrentShopName = reorderResult.copy(shopName = shop.name)
                    if (!cartStore.cart.value.isEmpty) {
                        _uiState.update {
                            it.copy(
                                reorderingOrderId = null,
                                pendingReplaceCart = readyWithCurrentShopName,
                            )
                        }
                    } else {
                        applyReorderToCart(readyWithCurrentShopName)
                    }
                }
            }
        }
    }

    private fun applyReorderToCart(ready: ReorderResult.Ready) {
        val notice =
            CartReorderNotice(
                pricesChanged = ready.pricesChanged,
                skippedItemNames = ready.skippedItemNames,
            ).takeIf { it.hasNotice }

        cartStore.replaceCart(
            shopId = ready.shopId,
            shopName = ready.shopName,
            lines = ready.lines,
            reorderNotice = notice,
        )

        _uiState.update {
            it.copy(
                reorderingOrderId = null,
                pendingReplaceCart = null,
                reorderMessage = null,
                navigateToCart = true,
            )
        }
    }

    private fun mapReorderError(throwable: Throwable): MyOrdersReorderMessage {
        val apiError = throwable as? ApiException ?: return MyOrdersReorderMessage.NetworkError
        return when (apiError.code) {
            ApiException.CODE_NETWORK_ERROR -> MyOrdersReorderMessage.NetworkError
            else -> MyOrdersReorderMessage.ServerMessage(apiError.message)
        }
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }
}

package io.github.harshk160.limen.presentation.screens.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.data.cart.CartStore
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.source.remote.ApiException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CartViewModel(
    private val cartStore: CartStore,
    private val orderRepository: OrderRepository,
) : ViewModel() {
    companion object {
        private const val CODE_SHOP_NOT_ACCEPTING = "SHOP_NOT_ACCEPTING"
        private const val CODE_INVALID_ITEM = "INVALID_ITEM"
        private const val CODE_INVALID_QUANTITY = "INVALID_QUANTITY"
        private const val CODE_SHOP_NOT_FOUND = "SHOP_NOT_FOUND"
    }

    private val _uiState = MutableStateFlow(CartUiState(cart = cartStore.cart.value))
    val uiState: StateFlow<CartUiState> = _uiState.asStateFlow()

    init {
        cartStore.cart
            .onEach { cart ->
                _uiState.update { it.copy(cart = cart) }
            }
            .launchIn(viewModelScope)
    }

    fun onUiEvent(event: CartUiEvent) {
        when (event) {
            is CartUiEvent.Increment -> {
                if (_uiState.value.isPlacingOrder) return
                _uiState.update { it.copy(placeOrderError = null) }
                cartStore.increment(event.menuItemId)
            }

            is CartUiEvent.Decrement -> {
                if (_uiState.value.isPlacingOrder) return
                _uiState.update { it.copy(placeOrderError = null) }
                cartStore.decrement(event.menuItemId)
            }

            is CartUiEvent.RemoveLine -> {
                if (_uiState.value.isPlacingOrder) return
                _uiState.update { it.copy(placeOrderError = null) }
                cartStore.removeLine(event.menuItemId)
            }

            CartUiEvent.PlaceOrder -> placeOrder()

            CartUiEvent.DismissError -> {
                _uiState.update { it.copy(placeOrderError = null) }
            }
        }
    }

    fun onOrderPlacedHandled() {
        _uiState.update { it.copy(placedOrderId = null) }
    }

    private fun placeOrder() {
        val currentState = _uiState.value
        if (currentState.isPlacingOrder) return

        val cart = currentState.cart
        val shopId = cart.shopId
        if (shopId.isNullOrBlank() || cart.lines.isEmpty()) return

        val request =
            PlaceOrderRequest(
                shopId = shopId,
                items =
                cart.lines.map { line ->
                    OrderItemRequest(
                        menuItemId = line.menuItemId,
                        quantity = line.quantity,
                    )
                },
            )

        _uiState.update { it.copy(isPlacingOrder = true, placeOrderError = null) }

        viewModelScope.launch {
            val result = orderRepository.placeOrder(request)
            result.fold(
                onSuccess = { order ->
                    cartStore.clear()
                    _uiState.update { state ->
                        state.copy(
                            isPlacingOrder = false,
                            placeOrderError = null,
                            placedOrderId = order.id,
                        )
                    }
                },
                onFailure = { throwable ->
                    val error = mapPlaceOrderError(throwable)
                    _uiState.update { state ->
                        state.copy(
                            isPlacingOrder = false,
                            placeOrderError = error,
                        )
                    }
                },
            )
        }
    }

    private fun mapPlaceOrderError(throwable: Throwable): PlaceOrderError {
        val apiError = throwable as? ApiException ?: return PlaceOrderError.Network
        return when (apiError.code) {
            CODE_SHOP_NOT_ACCEPTING -> PlaceOrderError.ShopNotAccepting
            CODE_INVALID_ITEM -> PlaceOrderError.InvalidItem
            CODE_INVALID_QUANTITY -> PlaceOrderError.InvalidQuantity
            CODE_SHOP_NOT_FOUND -> PlaceOrderError.ShopNotFound
            ApiException.CODE_NETWORK_ERROR -> PlaceOrderError.Network
            else -> PlaceOrderError.ServerMessage(apiError.message)
        }
    }
}

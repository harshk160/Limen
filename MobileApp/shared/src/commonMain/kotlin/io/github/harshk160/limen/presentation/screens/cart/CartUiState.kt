package io.github.harshk160.limen.presentation.screens.cart

import io.github.harshk160.limen.core.money.OrderAmounts
import io.github.harshk160.limen.data.cart.Cart
import io.github.harshk160.limen.data.cart.CartLine
import io.github.harshk160.limen.data.cart.CartReorderNotice

sealed interface PlaceOrderError {
    data object ShopNotAccepting : PlaceOrderError
    data object InvalidItem : PlaceOrderError
    data object InvalidQuantity : PlaceOrderError
    data object ShopNotFound : PlaceOrderError
    data object Network : PlaceOrderError
    data class ServerMessage(val message: String) : PlaceOrderError
}

data class CartUiState(
    val cart: Cart = Cart(),
    val isPlacingOrder: Boolean = false,
    val placeOrderError: PlaceOrderError? = null,
    val placedOrderId: String? = null,
) {
    val isEmpty: Boolean
        get() = cart.isEmpty

    val shopName: String
        get() = cart.shopName.orEmpty()

    val lines: List<CartLine>
        get() = cart.lines

    val amounts: OrderAmounts?
        get() = cart.amounts

    val reorderNotice: CartReorderNotice?
        get() = cart.reorderNotice?.takeIf { it.hasNotice }

    val isPlaceOrderEnabled: Boolean
        get() = !isEmpty && !isPlacingOrder
}

sealed interface CartUiEvent {
    data class Increment(val menuItemId: String) : CartUiEvent
    data class Decrement(val menuItemId: String) : CartUiEvent
    data class RemoveLine(val menuItemId: String) : CartUiEvent
    data object PlaceOrder : CartUiEvent
    data object DismissError : CartUiEvent
}

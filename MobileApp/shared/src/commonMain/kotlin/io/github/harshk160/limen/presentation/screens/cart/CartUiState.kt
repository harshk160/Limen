package io.github.harshk160.limen.presentation.screens.cart

import io.github.harshk160.limen.core.money.OrderAmounts
import io.github.harshk160.limen.data.cart.Cart
import io.github.harshk160.limen.data.cart.CartLine

data class CartUiState(
    val cart: Cart = Cart(),
) {
    val isEmpty: Boolean
        get() = cart.isEmpty

    val shopName: String
        get() = cart.shopName.orEmpty()

    val lines: List<CartLine>
        get() = cart.lines

    val amounts: OrderAmounts?
        get() = cart.amounts
}

sealed interface CartUiEvent {
    data class Increment(val menuItemId: String) : CartUiEvent
    data class Decrement(val menuItemId: String) : CartUiEvent
    data class RemoveLine(val menuItemId: String) : CartUiEvent
}

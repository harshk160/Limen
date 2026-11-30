package io.github.harshk160.limen.presentation.screens.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.data.cart.CartStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

class CartViewModel(
    private val cartStore: CartStore,
) : ViewModel() {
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
            is CartUiEvent.Increment -> cartStore.increment(event.menuItemId)
            is CartUiEvent.Decrement -> cartStore.decrement(event.menuItemId)
            is CartUiEvent.RemoveLine -> cartStore.removeLine(event.menuItemId)
        }
    }
}

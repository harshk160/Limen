package io.github.harshk160.limen.presentation.screens.shopdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.geo.distanceMeters
import io.github.harshk160.limen.core.geo.formatDistance
import io.github.harshk160.limen.data.cart.CartAddResult
import io.github.harshk160.limen.data.cart.CartStore
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.ApiException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShopDetailViewModel(
    private val shopId: String,
    private val shopRepository: ShopRepository,
    private val cartStore: CartStore,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            ShopDetailUiState(
                cart = cartStore.cart.value,
            ),
        )
    val uiState: StateFlow<ShopDetailUiState> = _uiState.asStateFlow()

    init {
        cartStore.cart
            .onEach { cart ->
                _uiState.update { it.copy(cart = cart) }
            }
            .launchIn(viewModelScope)

        loadShopAndMenu()
    }

    fun onUiEvent(event: ShopDetailUiEvent) {
        when (event) {
            ShopDetailUiEvent.Retry -> loadShopAndMenu()

            is ShopDetailUiEvent.AddItem -> addItem(event.item)

            is ShopDetailUiEvent.IncrementItem -> {
                if (!_uiState.value.isShopAcceptingOrders) return
                cartStore.increment(event.menuItemId)
            }

            is ShopDetailUiEvent.DecrementItem -> {
                if (!_uiState.value.isShopAcceptingOrders) return
                cartStore.decrement(event.menuItemId)
            }

            ShopDetailUiEvent.ConfirmStartNewCart -> confirmStartNewCart()

            ShopDetailUiEvent.KeepCurrentCart -> {
                _uiState.update { it.copy(crossShopDialog = null) }
            }

            ShopDetailUiEvent.DismissLimitMessage -> {
                _uiState.update { it.copy(isMaxDistinctLinesErrorVisible = false) }
            }
        }
    }

    private fun loadShopAndMenu() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            val shopDeferred = async { shopRepository.getShop(shopId) }
            val menuDeferred = async { shopRepository.getMenu(shopId) }

            val shopResult = shopDeferred.await()
            val menuResult = menuDeferred.await()

            val shop = shopResult.getOrNull()
            val menu = menuResult.getOrNull()

            if (shop != null && menu != null) {
                val distance =
                    formatDistance(
                        distanceMeters(
                            CampusLocation.CAMPUS_CENTER_LATITUDE,
                            CampusLocation.CAMPUS_CENTER_LONGITUDE,
                            shop.latitude,
                            shop.longitude,
                        ),
                    )
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        shop = shop,
                        formattedDistance = distance,
                        menuItems = menu,
                        errorMessage = null,
                    )
                }
            } else {
                val failure = shopResult.exceptionOrNull() ?: menuResult.exceptionOrNull()
                val message =
                    (failure as? ApiException)?.message
                        ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        errorMessage = message,
                    )
                }
            }
        }
    }

    private fun addItem(item: MenuItemDto) {
        val currentState = _uiState.value
        val shop = currentState.shop ?: return
        if (!currentState.isShopAcceptingOrders || !item.available) return

        when (val result = cartStore.addItem(shop.id, shop.name, item)) {
            CartAddResult.Added -> {
                _uiState.update { it.copy(isMaxDistinctLinesErrorVisible = false) }
            }

            is CartAddResult.DifferentShop -> {
                _uiState.update {
                    it.copy(
                        crossShopDialog =
                        CrossShopDialogState(
                            existingShopName = result.currentShopName,
                            pendingItem = item,
                        ),
                    )
                }
            }

            CartAddResult.MaxDistinctLinesReached -> {
                _uiState.update { it.copy(isMaxDistinctLinesErrorVisible = true) }
            }

            CartAddResult.MaxQuantityReached -> Unit
        }
    }

    private fun confirmStartNewCart() {
        val currentState = _uiState.value
        val shop = currentState.shop ?: return
        val dialog = currentState.crossShopDialog ?: return
        if (!currentState.isShopAcceptingOrders || !dialog.pendingItem.available) {
            _uiState.update { it.copy(crossShopDialog = null) }
            return
        }

        cartStore.replaceCartAndAddItem(shop.id, shop.name, dialog.pendingItem)
        _uiState.update {
            it.copy(
                crossShopDialog = null,
                isMaxDistinctLinesErrorVisible = false,
            )
        }
    }
}

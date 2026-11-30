package io.github.harshk160.limen.presentation.screens.shopdetail

import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.data.cart.Cart

data class CrossShopDialogState(
    val existingShopName: String,
    val pendingItem: MenuItemDto,
)

data class ShopDetailUiState(
    val isLoading: Boolean = true,
    val shop: ShopDto? = null,
    val formattedDistance: String = "",
    val menuItems: List<MenuItemDto> = emptyList(),
    val cart: Cart = Cart(),
    val errorMessage: String? = null,
    val isMaxDistinctLinesErrorVisible: Boolean = false,
    val crossShopDialog: CrossShopDialogState? = null,
) {
    val isShopPaused: Boolean
        get() = shop?.status == ShopStatus.PAUSED

    val isShopAcceptingOrders: Boolean
        get() = shop != null && shop.status != ShopStatus.PAUSED

    fun quantityInCartForShop(menuItemId: String): Int =
        if (cart.shopId == shop?.id) {
            cart.quantityOf(menuItemId)
        } else {
            0
        }
}

sealed interface ShopDetailUiEvent {
    data object Retry : ShopDetailUiEvent
    data class AddItem(val item: MenuItemDto) : ShopDetailUiEvent
    data class IncrementItem(val menuItemId: String) : ShopDetailUiEvent
    data class DecrementItem(val menuItemId: String) : ShopDetailUiEvent
    data object ConfirmStartNewCart : ShopDetailUiEvent
    data object KeepCurrentCart : ShopDetailUiEvent
    data object DismissLimitMessage : ShopDetailUiEvent
}

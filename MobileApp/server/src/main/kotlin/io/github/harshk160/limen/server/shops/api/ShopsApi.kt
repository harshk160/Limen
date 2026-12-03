package io.github.harshk160.limen.server.shops.api

import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.menu.MenuValidationError

sealed interface UpdateStatusResult {
    data class Updated(
        val shop: ShopDto,
    ) : UpdateStatusResult

    data object NotFound : UpdateStatusResult

    data object NotOwner : UpdateStatusResult
}

sealed interface MenuChangeResult {
    data class Changed(
        val item: MenuItemDto,
    ) : MenuChangeResult

    data object Deleted : MenuChangeResult

    data object NoShop : MenuChangeResult

    data object ItemNotFound : MenuChangeResult

    data class Invalid(
        val error: MenuValidationError,
    ) : MenuChangeResult

    data object DuplicateName : MenuChangeResult

    data object LimitReached : MenuChangeResult
}

interface ShopService {
    fun listShops(): List<ShopDto>

    fun getShop(id: String): ShopDto?

    fun menuFor(shopId: String): List<MenuItemDto>?

    fun findMenuItem(
        shopId: String,
        itemId: String,
    ): MenuItemDto?

    fun shopOwnedBy(userId: String): ShopDto?

    fun updateStatus(
        shopId: String,
        requesterUserId: String,
        status: ShopStatus,
    ): UpdateStatusResult

    fun addMenuItem(
        ownerUserId: String,
        input: MenuItemInput,
    ): MenuChangeResult = MenuChangeResult.NoShop

    fun updateMenuItem(
        ownerUserId: String,
        itemId: String,
        input: MenuItemInput,
    ): MenuChangeResult = MenuChangeResult.NoShop

    fun deleteMenuItem(
        ownerUserId: String,
        itemId: String,
    ): MenuChangeResult = MenuChangeResult.NoShop
}

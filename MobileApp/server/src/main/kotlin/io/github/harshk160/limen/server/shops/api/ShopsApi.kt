package io.github.harshk160.limen.server.shops.api

import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.ShopDto

sealed interface UpdateStatusResult {
    data class Updated(
        val shop: ShopDto,
    ) : UpdateStatusResult

    data object NotFound : UpdateStatusResult

    data object NotOwner : UpdateStatusResult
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
}

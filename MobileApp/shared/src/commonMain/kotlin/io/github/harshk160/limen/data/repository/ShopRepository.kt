package io.github.harshk160.limen.data.repository

import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.dto.UpdateShopStatusRequest
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.source.remote.LimenApiClient

/**
 * Concrete shop repository (Koko convention).
 * Uses `:libs:core` DTOs/enums directly without duplicating domain models (deliberate, ADR-0001).
 */
class ShopRepository(
    private val apiClient: LimenApiClient,
    private val backgroundExecutor: BackgroundExecutor = BackgroundExecutor.IO,
) {
    suspend fun listShops(): Result<List<ShopDto>> = backgroundExecutor.execute {
        Result.success(apiClient.listShops())
    }

    suspend fun getShop(shopId: String): Result<ShopDto> = backgroundExecutor.execute {
        Result.success(apiClient.getShop(shopId))
    }

    suspend fun getMenu(shopId: String): Result<List<MenuItemDto>> = backgroundExecutor.execute {
        Result.success(apiClient.getShopMenu(shopId))
    }

    suspend fun getMyShop(): Result<ShopDto> = backgroundExecutor.execute {
        Result.success(apiClient.getMyShop())
    }

    suspend fun updateStatus(
        shopId: String,
        status: ShopStatus,
    ): Result<ShopDto> = backgroundExecutor.execute {
        Result.success(apiClient.updateShopStatus(shopId, UpdateShopStatusRequest(status)))
    }

    suspend fun addMenuItem(input: MenuItemInput): Result<MenuItemDto> = backgroundExecutor.execute {
        Result.success(apiClient.addMenuItem(input))
    }

    suspend fun updateMenuItem(
        itemId: String,
        input: MenuItemInput,
    ): Result<MenuItemDto> = backgroundExecutor.execute {
        Result.success(apiClient.updateMenuItem(itemId, input))
    }

    suspend fun deleteMenuItem(itemId: String): Result<Unit> = backgroundExecutor.execute {
        apiClient.deleteMenuItem(itemId)
        Result.success(Unit)
    }
}

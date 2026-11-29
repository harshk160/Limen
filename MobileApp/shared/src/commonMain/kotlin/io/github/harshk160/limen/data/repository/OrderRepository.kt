package io.github.harshk160.limen.data.repository

import io.github.harshk160.limen.core.dto.CompleteOrderRequest
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.source.remote.LimenApiClient

/**
 * Concrete order & settlement repository (Koko convention).
 * Uses `:libs:core` DTOs/enums/Money directly without duplicating domain models (deliberate, ADR-0001).
 */
class OrderRepository(
    private val apiClient: LimenApiClient,
    private val backgroundExecutor: BackgroundExecutor = BackgroundExecutor.IO,
) {
    // --- Buyer ---

    suspend fun placeOrder(request: PlaceOrderRequest): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.placeOrder(request))
    }

    suspend fun listBuyerOrders(): Result<List<OrderDto>> = backgroundExecutor.execute {
        Result.success(apiClient.listBuyerOrders())
    }

    suspend fun getBuyerOrder(orderId: String): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.getBuyerOrder(orderId))
    }

    suspend fun cancelBuyerOrder(orderId: String): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.cancelBuyerOrder(orderId))
    }

    // --- Seller ---

    suspend fun listShopOrders(): Result<List<OrderDto>> = backgroundExecutor.execute {
        Result.success(apiClient.listShopOrders())
    }

    suspend fun approveOrder(orderId: String): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.approveOrder(orderId))
    }

    suspend fun rejectOrder(orderId: String): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.rejectOrder(orderId))
    }

    suspend fun prepareOrder(orderId: String): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.prepareOrder(orderId))
    }

    suspend fun readyOrder(orderId: String): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.readyOrder(orderId))
    }

    suspend fun cancelShopOrder(orderId: String): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.cancelShopOrder(orderId))
    }

    suspend fun completeOrder(
        orderId: String,
        otp: String,
    ): Result<OrderDto> = backgroundExecutor.execute {
        Result.success(apiClient.completeOrder(orderId, CompleteOrderRequest(otp = otp)))
    }

    suspend fun listShopSettlements(): Result<List<SettlementDto>> = backgroundExecutor.execute {
        Result.success(apiClient.listShopSettlements())
    }
}

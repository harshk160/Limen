package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.money.OrderAmounts
import io.github.harshk160.limen.core.money.OrderLine
import kotlinx.serialization.Serializable

@Serializable
data class OrderItemRequest(
    val menuItemId: String,
    val quantity: Int,
)

@Serializable
data class PlaceOrderRequest(
    val shopId: String,
    val items: List<OrderItemRequest>,
)

@Serializable
data class CompleteOrderRequest(
    val otp: String,
)

@Serializable
data class OrderDto(
    val id: String,
    val shopId: String,
    val shopName: String,
    val buyerId: String,
    val buyerName: String,
    val status: OrderStatus,
    val lines: List<OrderLine>,
    val amounts: OrderAmounts,
    val createdAtMillis: Long,
    val statusSinceMillis: Long,
    val serverNowMillis: Long,
    val approvalDeadlineMillis: Long?,
    val paymentDeadlineMillis: Long?,
    val otp: String?,
)

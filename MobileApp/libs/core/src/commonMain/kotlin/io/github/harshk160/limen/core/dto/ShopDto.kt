package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.money.Money
import kotlinx.serialization.Serializable

@Serializable
data class ShopDto(
    val id: String,
    val name: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val status: ShopStatus,
    val avgPrepMinutes: Int,
)

@Serializable
data class MenuItemDto(
    val id: String,
    val shopId: String,
    val name: String,
    val price: Money,
    val imageUrl: String?,
    val available: Boolean,
)

@Serializable
data class UpdateShopStatusRequest(
    val status: ShopStatus,
)

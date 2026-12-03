package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.money.Money
import kotlinx.serialization.Serializable

@Serializable
data class MenuItemInput(
    val name: String,
    val price: Money,
    val available: Boolean = true,
)

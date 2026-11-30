package io.github.harshk160.limen.presentation.screens.shoplist

import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.geo.distanceMeters
import io.github.harshk160.limen.core.geo.formatDistance

data class ShopListItem(
    val shop: ShopDto,
    val distanceMeters: Int,
    val formattedDistance: String,
)

fun buildShopListItems(
    shops: List<ShopDto>,
    showNotAccepting: Boolean,
    originLat: Double = CampusLocation.CAMPUS_CENTER_LATITUDE,
    originLon: Double = CampusLocation.CAMPUS_CENTER_LONGITUDE,
): List<ShopListItem> =
    shops.asSequence()
        .filter { shop -> showNotAccepting || shop.status != ShopStatus.PAUSED }
        .map { shop ->
            val meters = distanceMeters(originLat, originLon, shop.latitude, shop.longitude)
            ShopListItem(
                shop = shop,
                distanceMeters = meters,
                formattedDistance = formatDistance(meters),
            )
        }
        .sortedWith(compareBy<ShopListItem> { it.distanceMeters }.thenBy { it.shop.name })
        .toList()

data class ShopListUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val showNotAccepting: Boolean = false,
    val shops: List<ShopListItem> = emptyList(),
    val isServerUnreachable: Boolean = false,
    val isLoggedOut: Boolean = false,
)

sealed interface ShopListUiEvent {
    data class ToggleShowNotAccepting(val show: Boolean) : ShopListUiEvent
    data object Refresh : ShopListUiEvent
    data object Logout : ShopListUiEvent
}

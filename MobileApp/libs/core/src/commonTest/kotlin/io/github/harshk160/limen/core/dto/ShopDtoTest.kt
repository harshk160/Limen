package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.money.Money
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShopDtoTest {
    @Test
    fun shopStatusRoundTripsThroughJson() {
        for (status in ShopStatus.entries) {
            val encoded = Json.encodeToString(status)
            assertEquals(status, Json.decodeFromString<ShopStatus>(encoded))
        }
    }

    @Test
    fun shopDtoRoundTripsThroughJson() {
        val shop =
            ShopDto(
                id = "shop-1",
                name = "Campus Canteen",
                description = "Quick snacks and beverages near the main block.",
                latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.0005,
                longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE - 0.0004,
                status = ShopStatus.ACCEPTING,
                avgPrepMinutes = 10,
            )

        val encoded = Json.encodeToString(shop)
        assertEquals(shop, Json.decodeFromString<ShopDto>(encoded))
    }

    @Test
    fun menuItemDtoRoundTripsWithMoneyEncodedAsBareNumber() {
        val item =
            MenuItemDto(
                id = "shop-1-item-1",
                shopId = "shop-1",
                name = "Veg Sandwich",
                price = Money(6_000L),
                imageUrl = null,
                available = true,
            )

        val encoded = Json.encodeToString(item)
        assertTrue(encoded.contains(""""price":6000"""), "Expected bare number price in: $encoded")
        assertEquals(item, Json.decodeFromString<MenuItemDto>(encoded))
    }

    @Test
    fun updateShopStatusRequestRoundTripsThroughJson() {
        val request = UpdateShopStatusRequest(status = ShopStatus.RUSH)
        val encoded = Json.encodeToString(request)
        assertEquals("""{"status":"RUSH"}""", encoded)
        assertEquals(request, Json.decodeFromString<UpdateShopStatusRequest>(encoded))
    }

    @Test
    fun campusLocationHasExpectedPlaceholderCoordinates() {
        assertEquals(30.7333, CampusLocation.CAMPUS_CENTER_LATITUDE)
        assertEquals(76.7794, CampusLocation.CAMPUS_CENTER_LONGITUDE)
    }
}

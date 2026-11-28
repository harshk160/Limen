package io.github.harshk160.limen.server.shops

import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.shops.api.UpdateStatusResult
import io.github.harshk160.limen.server.shops.internal.InMemoryShopStore
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InMemoryShopStoreTest {
    private val store = InMemoryShopStore.seeded()

    @Test
    fun seededShopsMatchSpecAndHaveDistinctNearbyCoordinates() {
        val shops = store.listShops()
        assertEquals(3, shops.size)

        assertEquals("shop-1", shops[0].id)
        assertEquals("Campus Canteen", shops[0].name)
        assertEquals(ShopStatus.ACCEPTING, shops[0].status)
        assertEquals(10, shops[0].avgPrepMinutes)

        assertEquals("shop-2", shops[1].id)
        assertEquals("Chai Point", shops[1].name)
        assertEquals(ShopStatus.RUSH, shops[1].status)
        assertEquals(15, shops[1].avgPrepMinutes)

        assertEquals("shop-3", shops[2].id)
        assertEquals("Roll Express", shops[2].name)
        assertEquals(ShopStatus.PAUSED, shops[2].status)
        assertEquals(12, shops[2].avgPrepMinutes)

        val coords = shops.map { it.latitude to it.longitude }.toSet()
        assertEquals(3, coords.size)
        for (shop in shops) {
            assertTrue(abs(shop.latitude - CampusLocation.CAMPUS_CENTER_LATITUDE) <= 0.002)
            assertTrue(abs(shop.longitude - CampusLocation.CAMPUS_CENTER_LONGITUDE) <= 0.002)
        }
    }

    @Test
    fun seededMenusHaveExpectedItemsAndPrices() {
        val shop1Menu = store.menuFor("shop-1")
        assertNotNull(shop1Menu)
        assertEquals(
            listOf(
                Triple("shop-1-item-1", "Veg Sandwich", Money(6_000L)),
                Triple("shop-1-item-2", "Masala Dosa", Money(8_000L)),
                Triple("shop-1-item-3", "Samosa (2 pcs)", Money(3_000L)),
                Triple("shop-1-item-4", "Cold Coffee", Money(5_000L)),
                Triple("shop-1-item-5", "Fresh Lime Soda", Money(3_500L)),
            ),
            shop1Menu.map { Triple(it.id, it.name, it.price) },
        )
        assertTrue(shop1Menu.all { it.shopId == "shop-1" && it.imageUrl == null && it.available })

        assertEquals(5, store.menuFor("shop-2")?.size)
        assertEquals(5, store.menuFor("shop-3")?.size)
        assertNull(store.menuFor("shop-unknown"))
    }

    @Test
    fun shopOwnedByResolvesKnownAndUnknownUsers() {
        assertEquals("shop-1", store.shopOwnedBy("u-seller-1")?.id)
        assertEquals("shop-2", store.shopOwnedBy("u-seller-2")?.id)
        assertEquals("shop-3", store.shopOwnedBy("u-seller-3")?.id)
        assertNull(store.shopOwnedBy("u-buyer-1"))
        assertNull(store.shopOwnedBy("u-does-not-exist"))
    }

    @Test
    fun findMenuItemResolvesKnownAndUnknownIds() {
        val dosa = store.findMenuItem("shop-1", "shop-1-item-2")
        assertNotNull(dosa)
        assertEquals("Masala Dosa", dosa.name)
        assertEquals(Money(8_000L), dosa.price)

        assertNull(store.findMenuItem("shop-unknown", "shop-1-item-2"))
        assertNull(store.findMenuItem("shop-1", "shop-1-item-999"))
        assertNull(store.findMenuItem("shop-1", "shop-2-item-1"))
    }

    @Test
    fun updateStatusEnforcesOwnershipAndPersistsChange() {
        val notFound = store.updateStatus("shop-missing", "u-seller-1", ShopStatus.PAUSED)
        assertEquals(UpdateStatusResult.NotFound, notFound)

        val notOwner = store.updateStatus("shop-1", "u-seller-2", ShopStatus.PAUSED)
        assertEquals(UpdateStatusResult.NotOwner, notOwner)
        assertEquals(ShopStatus.ACCEPTING, store.getShop("shop-1")?.status)

        val updated = store.updateStatus("shop-1", "u-seller-1", ShopStatus.RUSH)
        val success = assertIs<UpdateStatusResult.Updated>(updated)
        assertEquals(ShopStatus.RUSH, success.shop.status)
        assertEquals(ShopStatus.RUSH, store.getShop("shop-1")?.status)
    }

    @Test
    fun dtoJsonNeverExposesOwnerUserId() {
        val shopsJson = Json.encodeToString(store.listShops())
        assertFalse(shopsJson.contains("owner"))
        assertFalse(shopsJson.contains("u-seller-1"))
        assertFalse(shopsJson.contains("u-seller-2"))
        assertFalse(shopsJson.contains("u-seller-3"))

        val menuJson = Json.encodeToString(store.menuFor("shop-1")!!)
        assertFalse(menuJson.contains("owner"))
        assertFalse(menuJson.contains("u-seller-1"))
    }
}

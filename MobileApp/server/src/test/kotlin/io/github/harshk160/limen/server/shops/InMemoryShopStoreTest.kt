package io.github.harshk160.limen.server.shops

import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.menu.MENU_MAX_ITEMS_PER_SHOP
import io.github.harshk160.limen.core.menu.MENU_MAX_PRICE_PAISE
import io.github.harshk160.limen.core.menu.MENU_NAME_MAX_LENGTH
import io.github.harshk160.limen.core.menu.MenuValidationError
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.shops.api.MenuChangeResult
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

    @Test
    fun addMenuItemNormalizesAssignsMonotonicIdAndValidatesInput() {
        val noShop = store.addMenuItem("u-does-not-exist", MenuItemInput("Poha", Money(2_500L)))
        assertEquals(MenuChangeResult.NoShop, noShop)

        assertEquals(
            MenuChangeResult.Invalid(MenuValidationError.NameBlank),
            store.addMenuItem("u-seller-1", MenuItemInput("   ", Money(2_500L))),
        )
        assertEquals(
            MenuChangeResult.Invalid(MenuValidationError.NameTooLong),
            store.addMenuItem("u-seller-1", MenuItemInput("a".repeat(MENU_NAME_MAX_LENGTH + 1), Money(2_500L))),
        )
        assertEquals(
            MenuChangeResult.Invalid(MenuValidationError.NameHasControlCharacters),
            store.addMenuItem("u-seller-1", MenuItemInput("Poha\tSpecial", Money(2_500L))),
        )
        assertEquals(
            MenuChangeResult.Invalid(MenuValidationError.PriceOutOfRange),
            store.addMenuItem("u-seller-1", MenuItemInput("Poha", Money(0L))),
        )
        assertEquals(
            MenuChangeResult.Invalid(MenuValidationError.PriceOutOfRange),
            store.addMenuItem("u-seller-1", MenuItemInput("Poha", Money(MENU_MAX_PRICE_PAISE + 1L))),
        )

        val added =
            assertIs<MenuChangeResult.Changed>(
                store.addMenuItem("u-seller-1", MenuItemInput("  Poha  ", Money(2_500L), available = false)),
            )
        assertEquals("shop-1-item-6", added.item.id)
        assertEquals("shop-1", added.item.shopId)
        assertEquals("Poha", added.item.name)
        assertEquals(Money(2_500L), added.item.price)
        assertNull(added.item.imageUrl)
        assertFalse(added.item.available)
        assertEquals(added.item, store.findMenuItem("shop-1", "shop-1-item-6"))

        // Duplicate name is case-insensitive after trim within the same shop, allowed in another shop.
        assertEquals(
            MenuChangeResult.DuplicateName,
            store.addMenuItem("u-seller-1", MenuItemInput("  pOHa ", Money(3_000L))),
        )
        val otherShopAdded =
            assertIs<MenuChangeResult.Changed>(
                store.addMenuItem("u-seller-2", MenuItemInput("Poha", Money(3_000L))),
            )
        assertEquals("shop-2-item-6", otherShopAdded.item.id)
    }

    @Test
    fun updateMenuItemEnforcesOwnershipValidationAndUniqueNames() {
        assertEquals(
            MenuChangeResult.NoShop,
            store.updateMenuItem("u-missing", "shop-1-item-1", MenuItemInput("New", Money(1_000L))),
        )
        // Foreign item looks like ItemNotFound and leaves shop-1 untouched.
        assertEquals(
            MenuChangeResult.ItemNotFound,
            store.updateMenuItem("u-seller-2", "shop-1-item-1", MenuItemInput("Hacked", Money(1_000L))),
        )
        assertEquals("Veg Sandwich", store.findMenuItem("shop-1", "shop-1-item-1")?.name)

        // Updating to another existing item's name (different case/spaces) -> DuplicateName.
        assertEquals(
            MenuChangeResult.DuplicateName,
            store.updateMenuItem("u-seller-1", "shop-1-item-1", MenuItemInput("  masala dosa ", Money(6_500L))),
        )

        // Keeping its own name (with different case/price/availability) succeeds.
        val updated =
            assertIs<MenuChangeResult.Changed>(
                store.updateMenuItem(
                    "u-seller-1",
                    "shop-1-item-1",
                    MenuItemInput("  veg sandwich  ", Money(6_500L), available = false),
                ),
            )
        assertEquals("shop-1-item-1", updated.item.id)
        assertEquals("veg sandwich", updated.item.name)
        assertEquals(Money(6_500L), updated.item.price)
        assertNull(updated.item.imageUrl)
        assertFalse(updated.item.available)
        assertEquals(updated.item, store.findMenuItem("shop-1", "shop-1-item-1"))
    }

    @Test
    fun deleteMenuItemEnforcesOwnershipAndNeverReusesIds() {
        assertEquals(MenuChangeResult.NoShop, store.deleteMenuItem("u-missing", "shop-1-item-1"))
        assertEquals(MenuChangeResult.ItemNotFound, store.deleteMenuItem("u-seller-2", "shop-1-item-1"))
        assertNotNull(store.findMenuItem("shop-1", "shop-1-item-1"))

        val firstAdded =
            assertIs<MenuChangeResult.Changed>(
                store.addMenuItem("u-seller-1", MenuItemInput("Upma", Money(3_500L))),
            )
        assertEquals("shop-1-item-6", firstAdded.item.id)

        assertEquals(MenuChangeResult.Deleted, store.deleteMenuItem("u-seller-1", "shop-1-item-6"))
        assertNull(store.findMenuItem("shop-1", "shop-1-item-6"))
        assertEquals(MenuChangeResult.ItemNotFound, store.deleteMenuItem("u-seller-1", "shop-1-item-6"))

        val secondAdded =
            assertIs<MenuChangeResult.Changed>(
                store.addMenuItem("u-seller-1", MenuItemInput("Upma", Money(3_500L))),
            )
        assertEquals("shop-1-item-7", secondAdded.item.id)
    }

    @Test
    fun addMenuItemEnforcesPerShopLimitOfFiftyItems() {
        val initialSize = store.menuFor("shop-1")!!.size
        assertEquals(5, initialSize)

        for (i in 1..(MENU_MAX_ITEMS_PER_SHOP - initialSize)) {
            val result = store.addMenuItem("u-seller-1", MenuItemInput("Extra Item $i", Money(1_000L)))
            assertIs<MenuChangeResult.Changed>(result)
        }
        assertEquals(MENU_MAX_ITEMS_PER_SHOP, store.menuFor("shop-1")?.size)

        val fiftyFirst = store.addMenuItem("u-seller-1", MenuItemInput("Overflow Item", Money(1_000L)))
        assertEquals(MenuChangeResult.LimitReached, fiftyFirst)
    }
}

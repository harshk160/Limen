package io.github.harshk160.limen.server.shops.internal

import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.shops.api.UpdateStatusResult

internal class InMemoryShopStore(
    seededShops: List<ShopRecord>,
) : ShopService {
    internal data class ShopRecord(
        val ownerUserId: String,
        val shop: ShopDto,
        val menu: List<MenuItemDto>,
    )

    private val lock = Any()
    private val shopsById: LinkedHashMap<String, ShopRecord> =
        LinkedHashMap<String, ShopRecord>().apply {
            for (record in seededShops) {
                put(record.shop.id, record)
            }
        }

    override fun listShops(): List<ShopDto> = synchronized(lock) {
        shopsById.values.map { it.shop }
    }

    override fun getShop(id: String): ShopDto? = synchronized(lock) {
        shopsById[id]?.shop
    }

    override fun menuFor(shopId: String): List<MenuItemDto>? = synchronized(lock) {
        shopsById[shopId]?.menu?.toList()
    }

    override fun findMenuItem(
        shopId: String,
        itemId: String,
    ): MenuItemDto? = synchronized(lock) {
        shopsById[shopId]?.menu?.firstOrNull { it.id == itemId }
    }

    override fun shopOwnedBy(userId: String): ShopDto? = synchronized(lock) {
        shopsById.values.firstOrNull { it.ownerUserId == userId }?.shop
    }

    override fun updateStatus(
        shopId: String,
        requesterUserId: String,
        status: ShopStatus,
    ): UpdateStatusResult = synchronized(lock) {
        val existing = shopsById[shopId] ?: return@synchronized UpdateStatusResult.NotFound
        if (existing.ownerUserId != requesterUserId) {
            return@synchronized UpdateStatusResult.NotOwner
        }
        val updatedShop = existing.shop.copy(status = status)
        shopsById[shopId] = existing.copy(shop = updatedShop)
        UpdateStatusResult.Updated(updatedShop)
    }

    companion object {
        fun seeded(): InMemoryShopStore {
            val shop1 =
                ShopRecord(
                    ownerUserId = "u-seller-1",
                    shop =
                        ShopDto(
                            id = "shop-1",
                            name = "Campus Canteen",
                            description = "Quick snacks, dosas, and chilled drinks near the main block.",
                            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.0005,
                            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE + 0.0004,
                            status = ShopStatus.ACCEPTING,
                            avgPrepMinutes = 10,
                        ),
                    menu =
                        listOf(
                            menuItem("shop-1-item-1", "shop-1", "Veg Sandwich", 6_000L),
                            menuItem("shop-1-item-2", "shop-1", "Masala Dosa", 8_000L),
                            menuItem("shop-1-item-3", "shop-1", "Samosa (2 pcs)", 3_000L),
                            menuItem("shop-1-item-4", "shop-1", "Cold Coffee", 5_000L),
                            menuItem("shop-1-item-5", "shop-1", "Fresh Lime Soda", 3_500L),
                        ),
                )

            val shop2 =
                ShopRecord(
                    ownerUserId = "u-seller-2",
                    shop =
                        ShopDto(
                            id = "shop-2",
                            name = "Chai Point",
                            description = "Hot chai, Maggi, and bakery bites by the library lawn.",
                            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE - 0.0009,
                            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE + 0.0011,
                            status = ShopStatus.RUSH,
                            avgPrepMinutes = 15,
                        ),
                    menu =
                        listOf(
                            menuItem("shop-2-item-1", "shop-2", "Masala Chai", 1_500L),
                            menuItem("shop-2-item-2", "shop-2", "Bun Maska", 2_500L),
                            menuItem("shop-2-item-3", "shop-2", "Maggi", 4_500L),
                            menuItem("shop-2-item-4", "shop-2", "Veg Puff", 2_000L),
                            menuItem("shop-2-item-5", "shop-2", "Filter Coffee", 2_000L),
                        ),
                )

            val shop3 =
                ShopRecord(
                    ownerUserId = "u-seller-3",
                    shop =
                        ShopDto(
                            id = "shop-3",
                            name = "Roll Express",
                            description = "Freshly griddled rolls and noodles near the hostel gate.",
                            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.0014,
                            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE - 0.0012,
                            status = ShopStatus.PAUSED,
                            avgPrepMinutes = 12,
                        ),
                    menu =
                        listOf(
                            menuItem("shop-3-item-1", "shop-3", "Paneer Roll", 7_000L),
                            menuItem("shop-3-item-2", "shop-3", "Egg Roll", 6_500L),
                            menuItem("shop-3-item-3", "shop-3", "Veg Noodles", 6_000L),
                            menuItem("shop-3-item-4", "shop-3", "Spring Roll", 4_000L),
                            menuItem("shop-3-item-5", "shop-3", "Cold Drink", 2_500L),
                        ),
                )

            return InMemoryShopStore(listOf(shop1, shop2, shop3))
        }

        private fun menuItem(
            id: String,
            shopId: String,
            name: String,
            pricePaise: Long,
        ): MenuItemDto = MenuItemDto(
            id = id,
            shopId = shopId,
            name = name,
            price = Money(pricePaise),
            imageUrl = null,
            available = true,
        )
    }
}

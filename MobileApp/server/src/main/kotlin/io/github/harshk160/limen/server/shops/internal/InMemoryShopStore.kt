package io.github.harshk160.limen.server.shops.internal

import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.menu.MENU_MAX_ITEMS_PER_SHOP
import io.github.harshk160.limen.core.menu.normalized
import io.github.harshk160.limen.core.menu.validateMenuItemInput
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.shops.api.MenuChangeResult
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
    private val nextItemNumberByShopId: MutableMap<String, Int> =
        mutableMapOf<String, Int>().apply {
            for (record in seededShops) {
                val prefix = "${record.shop.id}-item-"
                val maxSeededNumber =
                    record.menu
                        .mapNotNull { item ->
                            if (item.id.startsWith(prefix)) {
                                item.id.removePrefix(prefix).toIntOrNull()
                            } else {
                                null
                            }
                        }.maxOrNull() ?: 0
                put(record.shop.id, maxOf(maxSeededNumber, record.menu.size) + 1)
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

    override fun addMenuItem(
        ownerUserId: String,
        input: MenuItemInput,
    ): MenuChangeResult = synchronized(lock) {
        val existing =
            shopsById.values.firstOrNull { it.ownerUserId == ownerUserId }
                ?: return@synchronized MenuChangeResult.NoShop
        val normalized = input.normalized()
        val validationError = validateMenuItemInput(normalized)
        if (validationError != null) {
            return@synchronized MenuChangeResult.Invalid(validationError)
        }
        if (existing.menu.size >= MENU_MAX_ITEMS_PER_SHOP) {
            return@synchronized MenuChangeResult.LimitReached
        }
        val duplicate = existing.menu.any { it.name.trim().equals(normalized.name, ignoreCase = true) }
        if (duplicate) {
            return@synchronized MenuChangeResult.DuplicateName
        }

        val shopId = existing.shop.id
        val nextNumber = nextItemNumberByShopId.getValue(shopId)
        nextItemNumberByShopId[shopId] = nextNumber + 1
        val createdItem =
            MenuItemDto(
                id = "$shopId-item-$nextNumber",
                shopId = shopId,
                name = normalized.name,
                price = normalized.price,
                imageUrl = null,
                available = normalized.available,
            )
        shopsById[shopId] = existing.copy(menu = existing.menu + createdItem)
        MenuChangeResult.Changed(createdItem)
    }

    override fun updateMenuItem(
        ownerUserId: String,
        itemId: String,
        input: MenuItemInput,
    ): MenuChangeResult = synchronized(lock) {
        val existing =
            shopsById.values.firstOrNull { it.ownerUserId == ownerUserId }
                ?: return@synchronized MenuChangeResult.NoShop
        val itemIndex = existing.menu.indexOfFirst { it.id == itemId }
        if (itemIndex < 0) {
            return@synchronized MenuChangeResult.ItemNotFound
        }
        val normalized = input.normalized()
        val validationError = validateMenuItemInput(normalized)
        if (validationError != null) {
            return@synchronized MenuChangeResult.Invalid(validationError)
        }
        val duplicate =
            existing.menu.any {
                it.id != itemId && it.name.trim().equals(normalized.name, ignoreCase = true)
            }
        if (duplicate) {
            return@synchronized MenuChangeResult.DuplicateName
        }

        val currentItem = existing.menu[itemIndex]
        val updatedItem =
            currentItem.copy(
                name = normalized.name,
                price = normalized.price,
                available = normalized.available,
            )
        val updatedMenu = existing.menu.toMutableList().apply { set(itemIndex, updatedItem) }
        shopsById[existing.shop.id] = existing.copy(menu = updatedMenu)
        MenuChangeResult.Changed(updatedItem)
    }

    override fun deleteMenuItem(
        ownerUserId: String,
        itemId: String,
    ): MenuChangeResult = synchronized(lock) {
        val existing =
            shopsById.values.firstOrNull { it.ownerUserId == ownerUserId }
                ?: return@synchronized MenuChangeResult.NoShop
        val itemExists = existing.menu.any { it.id == itemId }
        if (!itemExists) {
            return@synchronized MenuChangeResult.ItemNotFound
        }
        val updatedMenu = existing.menu.filterNot { it.id == itemId }
        shopsById[existing.shop.id] = existing.copy(menu = updatedMenu)
        MenuChangeResult.Deleted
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

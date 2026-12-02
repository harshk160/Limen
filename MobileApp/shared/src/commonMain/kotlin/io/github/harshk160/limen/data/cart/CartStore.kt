package io.github.harshk160.limen.data.cart

import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderAmounts
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

data class CartLine(
    val menuItemId: String,
    val name: String,
    val unitPrice: Money,
    val quantity: Int,
) {
    init {
        require(quantity in 1..CartStore.MAX_LINE_QUANTITY) {
            "CartLine quantity must be in 1..${CartStore.MAX_LINE_QUANTITY}, got $quantity"
        }
    }

    fun toOrderLine(): OrderLine = OrderLine(
        menuItemId = menuItemId,
        name = name,
        unitPrice = unitPrice,
        quantity = quantity,
    )

    val lineTotal: Money
        get() = toOrderLine().lineTotal()
}

data class CartReorderNotice(
    val pricesChanged: Boolean = false,
    val skippedItemNames: List<String> = emptyList(),
) {
    val hasNotice: Boolean
        get() = pricesChanged || skippedItemNames.isNotEmpty()
}

data class Cart(
    val shopId: String? = null,
    val shopName: String? = null,
    val lines: List<CartLine> = emptyList(),
    val reorderNotice: CartReorderNotice? = null,
) {
    val isEmpty: Boolean
        get() = lines.isEmpty()

    val itemCount: Int
        get() = lines.sumOf { it.quantity }

    val amounts: OrderAmounts?
        get() =
            if (lines.isEmpty()) {
                null
            } else {
                calculateOrderAmounts(lines.map { it.toOrderLine() })
            }

    fun quantityOf(menuItemId: String): Int = lines.firstOrNull { it.menuItemId == menuItemId }?.quantity ?: 0
}

sealed interface CartAddResult {
    data object Added : CartAddResult
    data class DifferentShop(
        val currentShopId: String,
        val currentShopName: String,
    ) : CartAddResult
    data object MaxDistinctLinesReached : CartAddResult
    data object MaxQuantityReached : CartAddResult
}

/**
 * In-memory single-shop buyer cart store. Enforces the same quantity (1..99) and distinct-line
 * (<= 20) limits as the backend and clears automatically when the user signs out.
 */
class CartStore(
    sessionFlow: Flow<Any?>? = null,
    scope: CoroutineScope? = null,
) {
    companion object {
        const val MAX_LINE_QUANTITY: Int = 99
        const val MAX_DISTINCT_LINES: Int = 20
    }

    private val _cart = MutableStateFlow(Cart())
    val cart: StateFlow<Cart> = _cart.asStateFlow()

    init {
        if (sessionFlow != null && scope != null) {
            sessionFlow
                .onEach { session ->
                    if (session == null) {
                        clear()
                    }
                }
                .launchIn(scope)
        }
    }

    fun addItem(
        shopId: String,
        shopName: String,
        item: MenuItemDto,
    ): CartAddResult {
        while (true) {
            val current = _cart.value
            if (current.lines.isNotEmpty() && current.shopId != shopId) {
                return CartAddResult.DifferentShop(
                    currentShopId = current.shopId.orEmpty(),
                    currentShopName = current.shopName.orEmpty(),
                )
            }

            val existingIndex = current.lines.indexOfFirst { it.menuItemId == item.id }
            val updatedCart =
                if (existingIndex >= 0) {
                    val existing = current.lines[existingIndex]
                    if (existing.quantity >= MAX_LINE_QUANTITY) {
                        return CartAddResult.MaxQuantityReached
                    }
                    val updatedLines = current.lines.toMutableList()
                    updatedLines[existingIndex] = existing.copy(quantity = existing.quantity + 1)
                    current.copy(lines = updatedLines)
                } else {
                    if (current.lines.size >= MAX_DISTINCT_LINES) {
                        return CartAddResult.MaxDistinctLinesReached
                    }
                    val newLine =
                        CartLine(
                            menuItemId = item.id,
                            name = item.name,
                            unitPrice = item.price,
                            quantity = 1,
                        )
                    Cart(
                        shopId = shopId,
                        shopName = shopName,
                        lines = current.lines + newLine,
                        reorderNotice = current.reorderNotice,
                    )
                }

            if (_cart.compareAndSet(current, updatedCart)) {
                return CartAddResult.Added
            }
        }
    }

    fun replaceCartAndAddItem(
        shopId: String,
        shopName: String,
        item: MenuItemDto,
    ): CartAddResult {
        val newCart =
            Cart(
                shopId = shopId,
                shopName = shopName,
                lines =
                listOf(
                    CartLine(
                        menuItemId = item.id,
                        name = item.name,
                        unitPrice = item.price,
                        quantity = 1,
                    ),
                ),
                reorderNotice = null,
            )
        _cart.value = newCart
        return CartAddResult.Added
    }

    fun replaceCart(
        shopId: String,
        shopName: String,
        lines: List<CartLine>,
        reorderNotice: CartReorderNotice? = null,
    ) {
        if (lines.isEmpty()) {
            clear()
            return
        }
        val cappedLines = lines.take(MAX_DISTINCT_LINES)
        val normalizedNotice = reorderNotice?.takeIf { it.hasNotice }
        _cart.value =
            Cart(
                shopId = shopId,
                shopName = shopName,
                lines = cappedLines,
                reorderNotice = normalizedNotice,
            )
    }

    fun increment(menuItemId: String) {
        _cart.update { current ->
            val index = current.lines.indexOfFirst { it.menuItemId == menuItemId }
            if (index < 0) return@update current
            val existing = current.lines[index]
            if (existing.quantity >= MAX_LINE_QUANTITY) return@update current
            val updatedLines = current.lines.toMutableList()
            updatedLines[index] = existing.copy(quantity = existing.quantity + 1)
            current.copy(lines = updatedLines)
        }
    }

    fun decrement(menuItemId: String) {
        _cart.update { current ->
            val index = current.lines.indexOfFirst { it.menuItemId == menuItemId }
            if (index < 0) return@update current
            val existing = current.lines[index]
            if (existing.quantity > 1) {
                val updatedLines = current.lines.toMutableList()
                updatedLines[index] = existing.copy(quantity = existing.quantity - 1)
                current.copy(lines = updatedLines)
            } else {
                val remaining = current.lines.filterNot { it.menuItemId == menuItemId }
                if (remaining.isEmpty()) {
                    Cart()
                } else {
                    current.copy(lines = remaining)
                }
            }
        }
    }

    fun removeLine(menuItemId: String) {
        _cart.update { current ->
            val remaining = current.lines.filterNot { it.menuItemId == menuItemId }
            if (remaining.isEmpty()) {
                Cart()
            } else {
                current.copy(lines = remaining)
            }
        }
    }

    fun clear() {
        _cart.value = Cart()
    }
}

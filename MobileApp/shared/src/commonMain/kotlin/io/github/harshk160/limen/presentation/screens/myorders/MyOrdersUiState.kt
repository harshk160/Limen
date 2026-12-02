package io.github.harshk160.limen.presentation.screens.myorders

import io.github.harshk160.limen.core.domain.OrderListSection
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.listSection
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.data.cart.CartLine
import io.github.harshk160.limen.data.cart.CartStore

data class BuyerOrderSection(
    val section: OrderListSection,
    val orders: List<OrderDto>,
)

fun groupBuyerOrders(orders: List<OrderDto>): List<BuyerOrderSection> {
    val grouped = orders.groupBy { it.status.listSection() }
    val orderedSections =
        listOf(
            OrderListSection.ACTIVE,
            OrderListSection.COMPLETED,
            OrderListSection.TIMED_OUT,
        )
    return orderedSections.mapNotNull { section ->
        val sectionOrders = grouped[section].orEmpty().sortedByDescending { it.createdAtMillis }
        if (sectionOrders.isEmpty()) {
            null
        } else {
            BuyerOrderSection(section = section, orders = sectionOrders)
        }
    }
}

sealed interface ReorderResult {
    data object NotAccepting : ReorderResult
    data object NothingAvailable : ReorderResult
    data class Ready(
        val shopId: String,
        val shopName: String,
        val lines: List<CartLine>,
        val pricesChanged: Boolean,
        val skippedItemNames: List<String>,
    ) : ReorderResult
}

fun buildReorder(
    order: OrderDto,
    menu: List<MenuItemDto>,
    shopStatus: ShopStatus,
): ReorderResult {
    if (shopStatus == ShopStatus.PAUSED) {
        return ReorderResult.NotAccepting
    }

    val menuById = menu.associateBy { it.id }
    val linesById = linkedMapOf<String, CartLine>()
    val skippedItemNames = mutableListOf<String>()
    var pricesChanged = false

    for (line in order.lines) {
        val currentItem = menuById[line.menuItemId]
        if (currentItem == null || !currentItem.available) {
            skippedItemNames += line.name
            continue
        }

        val existing = linesById[currentItem.id]
        if (existing != null) {
            if (currentItem.price != line.unitPrice) {
                pricesChanged = true
            }
            val combinedQuantity = (existing.quantity + line.quantity).coerceIn(1, CartStore.MAX_LINE_QUANTITY)
            linesById[currentItem.id] = existing.copy(quantity = combinedQuantity)
        } else if (linesById.size < CartStore.MAX_DISTINCT_LINES) {
            if (currentItem.price != line.unitPrice) {
                pricesChanged = true
            }
            linesById[currentItem.id] =
                CartLine(
                    menuItemId = currentItem.id,
                    name = currentItem.name,
                    unitPrice = currentItem.price,
                    quantity = line.quantity.coerceIn(1, CartStore.MAX_LINE_QUANTITY),
                )
        }
    }

    if (linesById.isEmpty()) {
        return ReorderResult.NothingAvailable
    }

    return ReorderResult.Ready(
        shopId = order.shopId,
        shopName = order.shopName,
        lines = linesById.values.toList(),
        pricesChanged = pricesChanged,
        skippedItemNames = skippedItemNames,
    )
}

sealed interface MyOrdersReorderMessage {
    data object ShopNotAccepting : MyOrdersReorderMessage
    data object NothingAvailable : MyOrdersReorderMessage
    data object NetworkError : MyOrdersReorderMessage
    data class ServerMessage(val message: String) : MyOrdersReorderMessage
}

data class MyOrdersUiState(
    val isLoading: Boolean = true,
    val sections: List<BuyerOrderSection> = emptyList(),
    val isServerUnreachable: Boolean = false,
    val reorderingOrderId: String? = null,
    val reorderMessage: MyOrdersReorderMessage? = null,
    val pendingReplaceCart: ReorderResult.Ready? = null,
    val navigateToCart: Boolean = false,
) {
    val isEmpty: Boolean
        get() = !isLoading && sections.isEmpty()

    val isReplaceCartDialogVisible: Boolean
        get() = pendingReplaceCart != null
}

sealed interface MyOrdersUiEvent {
    data class OrderAgain(val order: OrderDto) : MyOrdersUiEvent
    data object ConfirmReplaceCart : MyOrdersUiEvent
    data object DismissReplaceCart : MyOrdersUiEvent
    data object DismissReorderMessage : MyOrdersUiEvent
}

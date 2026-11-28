package io.github.harshk160.limen.core.money

import kotlinx.serialization.Serializable

const val DEFAULT_COMMISSION_BPS: Int = 500

@Serializable
data class OrderLine(
    val menuItemId: String,
    val name: String,
    val unitPrice: Money,
    val quantity: Int,
) {
    init {
        require(quantity in 1..99) { "OrderLine quantity must be in 1..99, got $quantity" }
    }

    fun lineTotal(): Money = unitPrice * quantity
}

@Serializable
data class OrderAmounts(
    val subtotal: Money,
    val platformCommission: Money,
    val customerPays: Money,
    val shopPayable: Money,
) {
    init {
        require(customerPays == shopPayable + platformCommission) {
            "Invariant violated: customerPays ($customerPays) != shopPayable ($shopPayable) + platformCommission ($platformCommission)"
        }
    }
}

fun calculateOrderAmounts(
    lines: List<OrderLine>,
    commissionBps: Int = DEFAULT_COMMISSION_BPS,
): OrderAmounts {
    require(lines.isNotEmpty()) { "Order must contain at least one line" }
    val subtotal = lines.fold(Money.ZERO) { acc, line -> acc + line.lineTotal() }
    val platformCommission = subtotal.multiplyByBasisPoints(commissionBps)
    val customerPays = subtotal + platformCommission
    val shopPayable = subtotal
    return OrderAmounts(
        subtotal = subtotal,
        platformCommission = platformCommission,
        customerPays = customerPays,
        shopPayable = shopPayable,
    )
}

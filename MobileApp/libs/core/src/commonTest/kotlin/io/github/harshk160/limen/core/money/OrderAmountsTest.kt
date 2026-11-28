package io.github.harshk160.limen.core.money

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OrderAmountsTest {
    @Test
    fun calculatesHundredRupeeOrderWithDefaultFivePercentCommission() {
        val lines =
            listOf(
                OrderLine(
                    menuItemId = "item-1",
                    name = "Masala Dosa",
                    unitPrice = Money(5_000L),
                    quantity = 2,
                ),
            )

        val amounts = calculateOrderAmounts(lines)
        assertEquals(Money(10_000L), amounts.subtotal)
        assertEquals(Money(500L), amounts.platformCommission)
        assertEquals(Money(10_500L), amounts.customerPays)
        assertEquals(Money(10_000L), amounts.shopPayable)
        assertEquals("\u20B9105.00", amounts.customerPays.format())
    }

    @Test
    fun rejectsEmptyLinesAndOutOfRangeQuantities() {
        assertFailsWith<IllegalArgumentException> { calculateOrderAmounts(emptyList()) }
        assertFailsWith<IllegalArgumentException> {
            OrderLine("item-1", "Tea", Money(1_500L), quantity = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            OrderLine("item-1", "Tea", Money(1_500L), quantity = 100)
        }
    }

    @Test
    fun orderLineAndOrderAmountsRoundTripThroughJson() {
        val line = OrderLine("item-1", "Samosa", Money(2_000L), 3)
        val encodedLine = Json.encodeToString(line)
        assertEquals(
            """{"menuItemId":"item-1","name":"Samosa","unitPrice":2000,"quantity":3}""",
            encodedLine,
        )
        assertEquals(line, Json.decodeFromString<OrderLine>(encodedLine))

        val amounts = calculateOrderAmounts(listOf(line))
        val encodedAmounts = Json.encodeToString(amounts)
        assertEquals(
            """{"subtotal":6000,"platformCommission":300,"customerPays":6300,"shopPayable":6000}""",
            encodedAmounts,
        )
        assertEquals(amounts, Json.decodeFromString<OrderAmounts>(encodedAmounts))
    }

    @Test
    fun invariantHoldsAcrossSubtotalAndBasisPointSweep() {
        val bpsValues = listOf(0, 250, 500, 999, 10_000)
        for (bps in bpsValues) {
            for (subtotalPaise in 0L..2_000L) {
                val amounts =
                    calculateOrderAmounts(
                        lines = listOf(OrderLine("sweep", "Item", Money(subtotalPaise), 1)),
                        commissionBps = bps,
                    )
                assertEquals(
                    amounts.shopPayable + amounts.platformCommission,
                    amounts.customerPays,
                    "Invariant failed for subtotal=$subtotalPaise, bps=$bps",
                )
                assertEquals(Money(subtotalPaise), amounts.subtotal)
                assertEquals(Money(subtotalPaise), amounts.shopPayable)
            }
        }
    }
}

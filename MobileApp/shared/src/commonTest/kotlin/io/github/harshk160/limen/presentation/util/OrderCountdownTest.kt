package io.github.harshk160.limen.presentation.util

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OrderCountdownTest {
    private fun sampleOrder(
        id: String = "ord-abcdef123456",
        status: OrderStatus,
        serverNowMillis: Long = 10_000L,
        approvalDeadlineMillis: Long? = null,
        paymentDeadlineMillis: Long? = null,
    ): OrderDto {
        val lines = listOf(OrderLine("shop-1-item-1", "Chai", Money(2_000L), 1))
        return OrderDto(
            id = id,
            shopId = "shop-1",
            shopName = "Campus Canteen",
            buyerId = "u-buyer-1",
            buyerName = "Buyer One",
            status = status,
            lines = lines,
            amounts = calculateOrderAmounts(lines),
            createdAtMillis = 1_000L,
            statusSinceMillis = 1_000L,
            serverNowMillis = serverNowMillis,
            approvalDeadlineMillis = approvalDeadlineMillis,
            paymentDeadlineMillis = paymentDeadlineMillis,
            otp = null,
        )
    }

    @Test
    fun remainingTimeUsesServerNowPlusLocalElapsedAndClampsAtZero() {
        assertEquals(
            179_999L,
            OrderCountdown.remainingMillis(
                deadlineMillis = 190_000L,
                serverNowMillis = 10_000L,
                localElapsedSincePollMillis = 1L,
            ),
        )
        assertEquals(
            0L,
            OrderCountdown.remainingMillis(
                deadlineMillis = 190_000L,
                serverNowMillis = 10_000L,
                localElapsedSincePollMillis = 200_000L,
            ),
        )
        assertNull(
            OrderCountdown.remainingMillis(
                deadlineMillis = null,
                serverNowMillis = 10_000L,
                localElapsedSincePollMillis = 5_000L,
            ),
        )
    }

    @Test
    fun formatMmSsFormatsBoundaryValuesAccurately() {
        assertEquals("02:59", OrderCountdown.formatMmSs(179_999L))
        assertEquals("03:00", OrderCountdown.formatMmSs(180_000L))
        assertEquals("00:00", OrderCountdown.formatMmSs(0L))
        assertEquals("00:00", OrderCountdown.formatMmSs(999L))
        assertEquals("00:00", OrderCountdown.formatMmSs(-5_000L))
        assertEquals("05:00", OrderCountdown.formatMmSs(300_000L))
    }

    @Test
    fun formatForOrderSelectsMatchingDeadlineByStatusAndReturnsNullOtherwise() {
        val created =
            sampleOrder(
                status = OrderStatus.CREATED,
                serverNowMillis = 10_000L,
                approvalDeadlineMillis = 190_000L,
                paymentDeadlineMillis = 400_000L,
            )
        assertEquals("02:59", OrderCountdown.formatForOrder(created, localElapsedSincePollMillis = 1L))

        val approved =
            sampleOrder(
                status = OrderStatus.APPROVED,
                serverNowMillis = 10_000L,
                approvalDeadlineMillis = 20_000L,
                paymentDeadlineMillis = 310_000L,
            )
        assertEquals("04:50", OrderCountdown.formatForOrder(approved, localElapsedSincePollMillis = 10_000L))

        val preparing =
            sampleOrder(
                status = OrderStatus.PREPARING,
                serverNowMillis = 10_000L,
                approvalDeadlineMillis = 190_000L,
                paymentDeadlineMillis = 310_000L,
            )
        assertNull(OrderCountdown.formatForOrder(preparing, localElapsedSincePollMillis = 0L))

        val createdNoDeadline = sampleOrder(status = OrderStatus.CREATED, approvalDeadlineMillis = null)
        assertNull(OrderCountdown.formatForOrder(createdNoDeadline, localElapsedSincePollMillis = 0L))

        assertEquals("123456", OrderCountdown.shortOrderId("ord-abcdef123456"))
        assertEquals("abc", OrderCountdown.shortOrderId("abc"))
    }
}

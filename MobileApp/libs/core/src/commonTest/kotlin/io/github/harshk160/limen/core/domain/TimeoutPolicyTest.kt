package io.github.harshk160.limen.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimeoutPolicyTest {
    private val policy = TimeoutPolicy(approvalWindowMillis = 180_000L, paymentWindowMillis = 300_000L)
    private val baseTime = 1_700_000_000_000L

    @Test
    fun approvalExpiryRespectsInclusiveBoundary() {
        assertNull(expiredStatus(OrderStatus.CREATED, baseTime, baseTime + 179_999L, policy))
        assertEquals(
            OrderStatus.APPROVAL_TIMED_OUT,
            expiredStatus(OrderStatus.CREATED, baseTime, baseTime + 180_000L, policy),
        )
        assertEquals(
            OrderStatus.APPROVAL_TIMED_OUT,
            expiredStatus(OrderStatus.CREATED, baseTime, baseTime + 180_001L, policy),
        )
    }

    @Test
    fun paymentExpiryRespectsInclusiveBoundary() {
        assertNull(expiredStatus(OrderStatus.APPROVED, baseTime, baseTime + 299_999L, policy))
        assertEquals(
            OrderStatus.PAYMENT_TIMED_OUT,
            expiredStatus(OrderStatus.APPROVED, baseTime, baseTime + 300_000L, policy),
        )
        assertEquals(
            OrderStatus.PAYMENT_TIMED_OUT,
            expiredStatus(OrderStatus.APPROVED, baseTime, baseTime + 300_001L, policy),
        )
    }

    @Test
    fun nonTimedStatusesNeverExpire() {
        val nonTimed = OrderStatus.entries - setOf(OrderStatus.CREATED, OrderStatus.APPROVED)
        for (status in nonTimed) {
            assertNull(
                expiredStatus(status, baseTime, baseTime + 10_000_000L, policy),
                "Status $status should never expire",
            )
        }
    }

    @Test
    fun canStartPaymentOnlyWhenApprovedAndInWindow() {
        assertTrue(canStartPayment(OrderStatus.APPROVED, baseTime, baseTime, policy))
        assertTrue(canStartPayment(OrderStatus.APPROVED, baseTime, baseTime + 299_999L, policy))
        assertFalse(canStartPayment(OrderStatus.APPROVED, baseTime, baseTime + 300_000L, policy))
        assertFalse(canStartPayment(OrderStatus.CREATED, baseTime, baseTime, policy))
        assertFalse(canStartPayment(OrderStatus.PAYMENT_CONFIRMED, baseTime, baseTime, policy))
        assertFalse(canStartPayment(OrderStatus.PAYMENT_TIMED_OUT, baseTime, baseTime, policy))
    }
}

package io.github.harshk160.limen.core.domain

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class DomainEnumsTest {
    @Test
    fun orderStatusListSectionMatchesEveryStatus() {
        val expected =
            mapOf(
                OrderStatus.CREATED to OrderListSection.ACTIVE,
                OrderStatus.APPROVED to OrderListSection.ACTIVE,
                OrderStatus.PAYMENT_CONFIRMED to OrderListSection.ACTIVE,
                OrderStatus.PREPARING to OrderListSection.ACTIVE,
                OrderStatus.READY to OrderListSection.ACTIVE,
                OrderStatus.COMPLETED to OrderListSection.COMPLETED,
                OrderStatus.APPROVAL_TIMED_OUT to OrderListSection.TIMED_OUT,
                OrderStatus.PAYMENT_TIMED_OUT to OrderListSection.TIMED_OUT,
                OrderStatus.REJECTED to OrderListSection.TIMED_OUT,
                OrderStatus.CANCELLED to OrderListSection.TIMED_OUT,
            )

        assertEquals(OrderStatus.entries.size, expected.size)
        for (status in OrderStatus.entries) {
            assertEquals(expected.getValue(status), status.listSection(), "Section mismatch for $status")
        }
    }

    @Test
    fun allDomainEnumsRoundTripThroughJson() {
        for (v in UserRole.entries) assertEquals(v, Json.decodeFromString(Json.encodeToString(v)))
        for (v in OrderStatus.entries) assertEquals(v, Json.decodeFromString(Json.encodeToString(v)))
        for (v in PaymentStatus.entries) assertEquals(v, Json.decodeFromString(Json.encodeToString(v)))
        for (v in SettlementStatus.entries) assertEquals(v, Json.decodeFromString(Json.encodeToString(v)))
        for (v in TransitionActor.entries) assertEquals(v, Json.decodeFromString(Json.encodeToString(v)))
        for (v in OrderListSection.entries) assertEquals(v, Json.decodeFromString(Json.encodeToString(v)))
    }
}

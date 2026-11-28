package io.github.harshk160.limen.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StateMachinesTest {
    @Test
    fun orderStateMachineMatchesExhaustiveExpectedTable() {
        val expected =
            setOf(
                Triple(OrderStatus.CREATED, OrderStatus.APPROVED, TransitionActor.SELLER),
                Triple(OrderStatus.CREATED, OrderStatus.REJECTED, TransitionActor.SELLER),
                Triple(OrderStatus.CREATED, OrderStatus.APPROVAL_TIMED_OUT, TransitionActor.SYSTEM),
                Triple(OrderStatus.CREATED, OrderStatus.CANCELLED, TransitionActor.BUYER),
                Triple(OrderStatus.APPROVED, OrderStatus.PAYMENT_CONFIRMED, TransitionActor.SYSTEM),
                Triple(OrderStatus.APPROVED, OrderStatus.PAYMENT_TIMED_OUT, TransitionActor.SYSTEM),
                Triple(OrderStatus.APPROVED, OrderStatus.CANCELLED, TransitionActor.BUYER),
                Triple(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.PREPARING, TransitionActor.SELLER),
                Triple(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.CANCELLED, TransitionActor.SELLER),
                Triple(OrderStatus.PREPARING, OrderStatus.READY, TransitionActor.SELLER),
                Triple(OrderStatus.PREPARING, OrderStatus.CANCELLED, TransitionActor.SELLER),
                Triple(OrderStatus.READY, OrderStatus.COMPLETED, TransitionActor.SELLER),
            )

        for (from in OrderStatus.entries) {
            for (to in OrderStatus.entries) {
                for (actor in TransitionActor.entries) {
                    val triple = Triple(from, to, actor)
                    assertEquals(
                        triple in expected,
                        OrderStateMachine.isAllowed(from, to, actor),
                        "Mismatch for ($from -> $to, actor=$actor)",
                    )
                }
            }
        }
    }

    @Test
    fun orderTerminalStatusesAndAllowedNextMatchSpec() {
        val expectedTerminal =
            setOf(
                OrderStatus.REJECTED,
                OrderStatus.APPROVAL_TIMED_OUT,
                OrderStatus.PAYMENT_TIMED_OUT,
                OrderStatus.CANCELLED,
                OrderStatus.COMPLETED,
            )

        for (status in OrderStatus.entries) {
            val isTerminal = status in expectedTerminal
            assertEquals(isTerminal, OrderStateMachine.isTerminal(status), "Terminal mismatch for $status")
            if (isTerminal) {
                assertTrue(OrderStateMachine.allowedNext(status).isEmpty(), "Terminal $status must have no outgoing edges")
            } else {
                assertFalse(OrderStateMachine.allowedNext(status).isEmpty(), "Non-terminal $status must have outgoing edges")
            }
        }

        assertEquals(
            setOf(OrderStatus.APPROVED, OrderStatus.REJECTED, OrderStatus.APPROVAL_TIMED_OUT, OrderStatus.CANCELLED),
            OrderStateMachine.allowedNext(OrderStatus.CREATED),
        )
        assertEquals(
            setOf(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.PAYMENT_TIMED_OUT, OrderStatus.CANCELLED),
            OrderStateMachine.allowedNext(OrderStatus.APPROVED),
        )
        assertEquals(
            setOf(OrderStatus.PREPARING, OrderStatus.CANCELLED),
            OrderStateMachine.allowedNext(OrderStatus.PAYMENT_CONFIRMED),
        )
        assertEquals(
            setOf(OrderStatus.READY, OrderStatus.CANCELLED),
            OrderStateMachine.allowedNext(OrderStatus.PREPARING),
        )
        assertEquals(
            setOf(OrderStatus.COMPLETED),
            OrderStateMachine.allowedNext(OrderStatus.READY),
        )
    }

    @Test
    fun paymentStateMachineMatchesExhaustiveExpectedTableAndTerminals() {
        val expected =
            setOf(
                PaymentStatus.CREATED to PaymentStatus.PENDING,
                PaymentStatus.PENDING to PaymentStatus.PAYMENT_REPORTED,
                PaymentStatus.PENDING to PaymentStatus.PAYMENT_FAILED,
                PaymentStatus.PENDING to PaymentStatus.UNKNOWN,
                PaymentStatus.UNKNOWN to PaymentStatus.PAYMENT_REPORTED,
                PaymentStatus.UNKNOWN to PaymentStatus.PAYMENT_FAILED,
                PaymentStatus.PAYMENT_REPORTED to PaymentStatus.VERIFICATION_PENDING,
                PaymentStatus.VERIFICATION_PENDING to PaymentStatus.VERIFIED,
                PaymentStatus.VERIFIED to PaymentStatus.REFUND_PENDING,
                PaymentStatus.REFUND_PENDING to PaymentStatus.REFUNDED,
            )

        for (from in PaymentStatus.entries) {
            for (to in PaymentStatus.entries) {
                assertEquals(
                    (from to to) in expected,
                    PaymentStateMachine.isAllowed(from, to),
                    "Mismatch for ($from -> $to)",
                )
            }
        }

        val expectedTerminal = setOf(PaymentStatus.PAYMENT_FAILED, PaymentStatus.REFUNDED)
        for (status in PaymentStatus.entries) {
            assertEquals(status in expectedTerminal, PaymentStateMachine.isTerminal(status))
            assertEquals(status in expectedTerminal, PaymentStateMachine.allowedNext(status).isEmpty())
        }
    }

    @Test
    fun settlementStateMachineMatchesExhaustiveExpectedTableAndTerminals() {
        val expected =
            setOf(
                SettlementStatus.NOT_DUE to SettlementStatus.SETTLEMENT_PENDING,
                SettlementStatus.SETTLEMENT_PENDING to SettlementStatus.SETTLED,
            )

        for (from in SettlementStatus.entries) {
            for (to in SettlementStatus.entries) {
                assertEquals(
                    (from to to) in expected,
                    SettlementStateMachine.isAllowed(from, to),
                    "Mismatch for ($from -> $to)",
                )
            }
        }

        assertFalse(SettlementStateMachine.isTerminal(SettlementStatus.NOT_DUE))
        assertFalse(SettlementStateMachine.isTerminal(SettlementStatus.SETTLEMENT_PENDING))
        assertTrue(SettlementStateMachine.isTerminal(SettlementStatus.SETTLED))
        assertTrue(SettlementStateMachine.allowedNext(SettlementStatus.SETTLED).isEmpty())
    }
}

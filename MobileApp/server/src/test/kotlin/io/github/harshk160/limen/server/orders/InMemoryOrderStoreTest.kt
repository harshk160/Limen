package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.TimeoutPolicy
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.FakeClock
import io.github.harshk160.limen.server.orders.api.CompleteResult
import io.github.harshk160.limen.server.orders.api.OrderEventListener
import io.github.harshk160.limen.server.orders.api.PaymentGateResult
import io.github.harshk160.limen.server.orders.api.PlaceOrderResult
import io.github.harshk160.limen.server.orders.api.TransitionResult
import io.github.harshk160.limen.server.orders.internal.InMemoryOrderStore
import io.github.harshk160.limen.server.shops.createShopService
import io.github.harshk160.limen.server.users.createUserService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InMemoryOrderStoreTest {
    private fun newHarness(initialMillis: Long = 1_000_000L): Pair<FakeClock, InMemoryOrderStore> {
        val clock = FakeClock(initialMillis = initialMillis)
        val shopService = createShopService()
        val userService = createUserService(passwordIterations = 1_000, demoPassword = "test-demo-password")
        val store =
            InMemoryOrderStore(
                shopService = shopService,
                userService = userService,
                clock = clock,
                timeoutPolicy = TimeoutPolicy(approvalWindowMillis = 180_000L, paymentWindowMillis = 300_000L),
            )
        return clock to store
    }

    @Test
    fun placeOrderUsesServerPricesMergesDuplicatesAndSnapshotsAmounts() {
        val (_, store) = newHarness(initialMillis = 500_000L)

        val placed =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder(
                    buyerId = "u-buyer-1",
                    request =
                    PlaceOrderRequest(
                        shopId = "shop-1",
                        items =
                        listOf(
                            OrderItemRequest("shop-1-item-2", 1),
                            OrderItemRequest("shop-1-item-2", 1),
                        ),
                    ),
                ),
            ).order

        assertEquals(OrderStatus.CREATED, placed.status)
        assertEquals(1, placed.lines.size)
        assertEquals("Masala Dosa", placed.lines[0].name)
        assertEquals(Money(8_000L), placed.lines[0].unitPrice)
        assertEquals(2, placed.lines[0].quantity)
        assertEquals(Money(16_000L), placed.amounts.subtotal)
        assertEquals(Money(800L), placed.amounts.platformCommission)
        assertEquals(Money(16_800L), placed.amounts.customerPays)
        assertEquals(Money(16_000L), placed.amounts.shopPayable)
        assertEquals(500_000L, placed.createdAtMillis)
        assertEquals(500_000L, placed.statusSinceMillis)
        assertEquals(500_000L, placed.serverNowMillis)
        assertEquals(680_000L, placed.approvalDeadlineMillis)
        assertNull(placed.paymentDeadlineMillis)
        assertNull(placed.otp)
    }

    @Test
    fun placeOrderRejectsInvalidShopsItemsQuantitiesAndLineCount() {
        val (_, store) = newHarness()

        assertEquals(
            PlaceOrderResult.ShopNotFound,
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-missing", listOf(OrderItemRequest("shop-1-item-1", 1)))),
        )
        assertEquals(
            PlaceOrderResult.ShopNotAccepting,
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-3", listOf(OrderItemRequest("shop-3-item-1", 1)))),
        )
        // RUSH shop-2 is allowed.
        assertIs<PlaceOrderResult.Placed>(
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-2", listOf(OrderItemRequest("shop-2-item-1", 1)))),
        )
        assertIs<PlaceOrderResult.InvalidItem>(
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", emptyList())),
        )
        assertIs<PlaceOrderResult.InvalidItem>(
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-2-item-1", 1)))),
        )
        assertEquals(
            PlaceOrderResult.InvalidQuantity,
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 0)))),
        )
        assertEquals(
            PlaceOrderResult.InvalidQuantity,
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 100)))),
        )
        assertEquals(
            PlaceOrderResult.InvalidQuantity,
            store.placeOrder(
                "u-buyer-1",
                PlaceOrderRequest(
                    "shop-1",
                    listOf(OrderItemRequest("shop-1-item-1", 60), OrderItemRequest("shop-1-item-1", 40)),
                ),
            ),
        )
        val tooManyLines = List(21) { OrderItemRequest("shop-1-item-1", 1) }
        assertIs<PlaceOrderResult.InvalidItem>(
            store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", tooManyLines)),
        )
    }

    @Test
    fun fullLifecycleIdempotencyAuditOtpVisibilityAndListenersWorkEndToEnd() {
        val (clock, store) = newHarness(initialMillis = 1_000_000L)
        val completedEvents = mutableListOf<OrderDto>()
        store.addListener(
            object : OrderEventListener {
                override fun onOrderCompleted(order: OrderDto) {
                    completedEvents += order
                }
            },
        )

        val placed =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1)))),
            ).order

        // Approve twice -> second call is idempotent and adds no duplicate audit entry.
        clock.advanceBy(10_000L)
        val approved1 =
            assertIs<TransitionResult.Ok>(
                store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1"),
            ).order
        assertEquals(OrderStatus.APPROVED, approved1.status)
        assertNull(approved1.approvalDeadlineMillis)
        assertEquals(1_010_000L + 300_000L, approved1.paymentDeadlineMillis)

        clock.advanceBy(5_000L)
        val approved2 =
            assertIs<TransitionResult.Ok>(
                store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1"),
            ).order
        assertEquals(1_010_000L, approved2.statusSinceMillis)
        assertEquals(1, store.auditLogFor(placed.id).size)

        // Cannot prepare before payment verification.
        val prematurePrepare =
            assertIs<TransitionResult.NotAllowed>(
                store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.PREPARING, actorShopId = "shop-1"),
            )
        assertEquals(OrderStatus.APPROVED, prematurePrepare.from)
        assertEquals(OrderStatus.PREPARING, prematurePrepare.to)

        // Payment gate allows payment while APPROVED and in window.
        val gate = assertIs<PaymentGateResult.Payable>(store.paymentGate(placed.id, "u-buyer-1"))
        assertEquals(placed.amounts, gate.amounts)
        assertEquals(PaymentGateResult.NotFound, store.paymentGate(placed.id, "u-buyer-2"))

        // Verify payment (SYSTEM) -> generates OTP, hidden until READY.
        clock.advanceBy(5_000L)
        val paid = assertIs<TransitionResult.Ok>(store.onPaymentVerified(placed.id)).order
        assertEquals(OrderStatus.PAYMENT_CONFIRMED, paid.status)
        assertNull(paid.approvalDeadlineMillis)
        assertNull(paid.paymentDeadlineMillis)
        assertNull(paid.otp)
        assertNull(store.getOrderForBuyer(placed.id, "u-buyer-1")?.otp)

        // Complete before READY fails with NotReady.
        assertEquals(CompleteResult.NotReady, store.complete(placed.id, "shop-1", "0000"))

        // Prepare -> Ready.
        clock.advanceBy(5_000L)
        assertIs<TransitionResult.Ok>(
            store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.PREPARING, actorShopId = "shop-1"),
        )
        // Buyer cannot cancel a PREPARING order.
        assertIs<TransitionResult.NotAllowed>(
            store.applyTransition(placed.id, TransitionActor.BUYER, OrderStatus.CANCELLED, actorBuyerId = "u-buyer-1"),
        )

        clock.advanceBy(5_000L)
        val readyForSeller =
            assertIs<TransitionResult.Ok>(
                store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.READY, actorShopId = "shop-1"),
            ).order
        assertNull(readyForSeller.otp)
        assertNull(store.getOrderForShop(placed.id, "shop-1")?.otp)
        assertNull(store.getOrderForBuyer(placed.id, "u-buyer-2"))

        val readyForBuyer = store.getOrderForBuyer(placed.id, "u-buyer-1")
        assertNotNull(readyForBuyer)
        val otp = readyForBuyer.otp
        assertNotNull(otp)
        assertTrue(otp.matches(Regex("\\d{4}")), "Expected 4-digit OTP, got $otp")

        // 4 wrong OTP attempts still allow the 5th attempt with the correct OTP to succeed.
        val wrongOtp = if (otp == "0000") "9999" else "0000"
        for (attempt in 1..4) {
            val wrong = assertIs<CompleteResult.WrongOtp>(store.complete(placed.id, "shop-1", wrongOtp))
            assertEquals(5 - attempt, wrong.attemptsLeft)
        }

        val completed = assertIs<CompleteResult.Completed>(store.complete(placed.id, "shop-1", otp)).order
        assertEquals(OrderStatus.COMPLETED, completed.status)
        assertNull(completed.otp)
        assertNull(store.getOrderForBuyer(placed.id, "u-buyer-1")?.otp)
        assertEquals(1, completedEvents.size)
        assertEquals(placed.id, completedEvents[0].id)
        assertEquals(5, store.auditLogFor(placed.id).size)
    }

    @Test
    fun fifthWrongOtpLocksOrderEvenAgainstSubsequentCorrectOtp() {
        val (_, store) = newHarness()
        val placed =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1)))),
            ).order
        assertIs<TransitionResult.Ok>(
            store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1"),
        )
        assertIs<TransitionResult.Ok>(store.onPaymentVerified(placed.id))
        assertIs<TransitionResult.Ok>(
            store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.PREPARING, actorShopId = "shop-1"),
        )
        assertIs<TransitionResult.Ok>(
            store.applyTransition(placed.id, TransitionActor.SELLER, OrderStatus.READY, actorShopId = "shop-1"),
        )

        val otp = assertNotNull(store.getOrderForBuyer(placed.id, "u-buyer-1")?.otp)
        val wrongOtp = if (otp == "0000") "9999" else "0000"

        repeat(4) {
            assertIs<CompleteResult.WrongOtp>(store.complete(placed.id, "shop-1", wrongOtp))
        }
        assertEquals(CompleteResult.Locked, store.complete(placed.id, "shop-1", wrongOtp))
        assertEquals(CompleteResult.Locked, store.complete(placed.id, "shop-1", otp))
    }

    @Test
    fun lazyExpiryTransitionsAtExactWindowBoundariesAndBlocksPaymentGate() {
        val (clock, store) = newHarness(initialMillis = 2_000_000L)

        // Approval window: 180_000 ms
        val unapproved =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1)))),
            ).order

        clock.advanceBy(179_999L)
        assertEquals(OrderStatus.CREATED, store.getOrderForBuyer(unapproved.id, "u-buyer-1")?.status)

        clock.advanceBy(1L)
        val approvalExpired = store.getOrderForBuyer(unapproved.id, "u-buyer-1")
        assertEquals(OrderStatus.APPROVAL_TIMED_OUT, approvalExpired?.status)
        assertNull(approvalExpired?.approvalDeadlineMillis)

        // Payment window: 300_000 ms
        val forPayment =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1)))),
            ).order
        assertIs<TransitionResult.Ok>(
            store.applyTransition(forPayment.id, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1"),
        )

        clock.advanceBy(299_999L)
        assertEquals(OrderStatus.APPROVED, store.getOrderForBuyer(forPayment.id, "u-buyer-1")?.status)
        assertIs<PaymentGateResult.Payable>(store.paymentGate(forPayment.id, "u-buyer-1"))

        clock.advanceBy(1L)
        val gateAfterTimeout = assertIs<PaymentGateResult.NotPayable>(store.paymentGate(forPayment.id, "u-buyer-1"))
        assertEquals(OrderStatus.PAYMENT_TIMED_OUT, gateAfterTimeout.status)
        val paymentExpired = store.getOrderForBuyer(forPayment.id, "u-buyer-1")
        assertEquals(OrderStatus.PAYMENT_TIMED_OUT, paymentExpired?.status)
        assertNull(paymentExpired?.paymentDeadlineMillis)
    }

    @Test
    fun conflictingTransitionsAndPostPaymentCancelListenerBehavePerStateMachine() {
        val (_, store) = newHarness()
        val cancelledAfterPayment = mutableListOf<OrderDto>()
        store.addListener(
            object : OrderEventListener {
                override fun onOrderCancelledAfterPayment(order: OrderDto) {
                    cancelledAfterPayment += order
                }
            },
        )

        // Rejected order cannot be approved.
        val order1 =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1)))),
            ).order
        assertIs<TransitionResult.Ok>(
            store.applyTransition(order1.id, TransitionActor.SELLER, OrderStatus.REJECTED, actorShopId = "shop-1"),
        )
        assertIs<TransitionResult.NotAllowed>(
            store.applyTransition(order1.id, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1"),
        )

        // Seller cancel after payment fires onOrderCancelledAfterPayment.
        val order2 =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder("u-buyer-1", PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1)))),
            ).order
        assertIs<TransitionResult.Ok>(
            store.applyTransition(order2.id, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1"),
        )
        assertIs<TransitionResult.Ok>(store.onPaymentVerified(order2.id))
        assertIs<TransitionResult.Ok>(
            store.applyTransition(order2.id, TransitionActor.SELLER, OrderStatus.CANCELLED, actorShopId = "shop-1"),
        )
        assertEquals(listOf(order2.id), cancelledAfterPayment.map { it.id })
    }
}

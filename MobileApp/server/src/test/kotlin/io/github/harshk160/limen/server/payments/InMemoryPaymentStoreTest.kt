package io.github.harshk160.limen.server.payments

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.domain.TimeoutPolicy
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.FakeClock
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.orders.api.CompleteResult
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.orders.api.PlaceOrderResult
import io.github.harshk160.limen.server.orders.api.TransitionResult
import io.github.harshk160.limen.server.orders.createOrderService
import io.github.harshk160.limen.server.orders.internal.InMemoryOrderStore
import io.github.harshk160.limen.server.payments.api.CreatePaymentResult
import io.github.harshk160.limen.server.payments.api.PaymentService
import io.github.harshk160.limen.server.payments.api.ReportPaymentResult
import io.github.harshk160.limen.server.payments.api.SimulateVerificationResult
import io.github.harshk160.limen.server.payments.internal.InMemoryPaymentStore
import io.github.harshk160.limen.server.shops.createShopService
import io.github.harshk160.limen.server.users.createUserService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InMemoryPaymentStoreTest {
    private data class Harness(
        val clock: FakeClock,
        val orderService: OrderService,
        val paymentService: PaymentService,
        val config: ServerConfig,
    )

    private fun newHarness(
        initialMillis: Long = 1_000_000L,
        simulatedVerificationEnabled: Boolean = true,
    ): Harness {
        val clock = FakeClock(initialMillis = initialMillis)
        val config =
            ServerConfig(
                jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
                passwordIterations = 1_000,
                demoPassword = "test-demo-password",
                timeoutPolicy = TimeoutPolicy(approvalWindowMillis = 180_000L, paymentWindowMillis = 300_000L),
                expiryJobIntervalMillis = 0L,
                platformUpiId = "limen.test@okaxis",
                platformPayeeName = "Limen Test",
                simulatedVerificationEnabled = simulatedVerificationEnabled,
            )
        val shopService = createShopService()
        val userService = createUserService(config.passwordIterations, config.demoPassword)
        val orderService = createOrderService(shopService, userService, clock, config.timeoutPolicy)
        val paymentService = createPaymentService(orderService, config, clock)
        return Harness(clock, orderService, paymentService, config)
    }

    private fun Harness.placeTwoMasalaDosas(buyerId: String = "u-buyer-1"): OrderDto =
        assertIs<PlaceOrderResult.Placed>(
            orderService.placeOrder(
                buyerId = buyerId,
                request = PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-2", 2))),
            ),
        ).order

    private fun Harness.approve(orderId: String): OrderDto =
        assertIs<TransitionResult.Ok>(
            orderService.applyTransition(orderId, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1"),
        ).order

    @Test
    fun createAttemptEnforcesOrderGateIdempotentPendingInProgressAndRetryAfterFailure() {
        val h = newHarness()
        val order = h.placeTwoMasalaDosas()

        // Cannot create payment before seller approves.
        val unapproved = assertIs<CreatePaymentResult.OrderNotPayable>(h.paymentService.createAttempt(order.id, "u-buyer-1"))
        assertEquals(OrderStatus.CREATED, unapproved.orderStatus)

        h.approve(order.id)

        // Other buyer cannot create or inspect payment.
        assertEquals(CreatePaymentResult.OrderNotFound, h.paymentService.createAttempt(order.id, "u-buyer-2"))

        val created = assertIs<CreatePaymentResult.Created>(h.paymentService.createAttempt(order.id, "u-buyer-1"))
        assertTrue(created.payment.id.startsWith("pay-"))
        assertEquals(PaymentStatus.PENDING, created.payment.status)
        assertEquals(Money(16_800L), created.payment.amount)
        assertEquals("SIMULATED", created.payment.verificationMode)
        assertFalse(created.payment.requiresAttention)
        assertEquals(created.payment.id, created.instructions.attemptId)
        assertEquals(Money(16_800L), created.instructions.amount)
        assertEquals("limen.test@okaxis", created.instructions.payeeUpiId)
        assertEquals("Limen Test", created.instructions.payeeName)
        assertEquals("Limen order ${order.id.takeLast(6)}", created.instructions.transactionNote)

        // Second create while PENDING returns Existing with same id.
        val existing = assertIs<CreatePaymentResult.Existing>(h.paymentService.createAttempt(order.id, "u-buyer-1"))
        assertEquals(created.payment.id, existing.payment.id)
        assertEquals(created.instructions, existing.instructions)

        // NO_RESPONSE maps to UNKNOWN (never PAYMENT_FAILED) and blocks new attempts.
        val unknown =
            assertIs<ReportPaymentResult.Updated>(
                h.paymentService.report(created.payment.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.NO_RESPONSE)),
            ).payment
        assertEquals(PaymentStatus.UNKNOWN, unknown.status)
        val blockedAfterNoResponse =
            assertIs<CreatePaymentResult.AttemptInProgress>(h.paymentService.createAttempt(order.id, "u-buyer-1"))
        assertEquals(created.payment.id, blockedAfterNoResponse.payment.id)

        // FAILURE from UNKNOWN transitions to PAYMENT_FAILED and allows creating a new attempt.
        val failed =
            assertIs<ReportPaymentResult.Updated>(
                h.paymentService.report(created.payment.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.FAILURE)),
            ).payment
        assertEquals(PaymentStatus.PAYMENT_FAILED, failed.status)

        val retry = assertIs<CreatePaymentResult.Created>(h.paymentService.createAttempt(order.id, "u-buyer-1"))
        assertNotEquals(created.payment.id, retry.payment.id)
        assertEquals(PaymentStatus.PENDING, retry.payment.status)

        // SUBMITTED also maps to UNKNOWN and blocks new attempts.
        val submitted =
            assertIs<ReportPaymentResult.Updated>(
                h.paymentService.report(retry.payment.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.SUBMITTED)),
            ).payment
        assertEquals(PaymentStatus.UNKNOWN, submitted.status)
        assertIs<CreatePaymentResult.AttemptInProgress>(h.paymentService.createAttempt(order.id, "u-buyer-1"))

        // UNKNOWN -> SUCCESS -> PAYMENT_REPORTED works.
        val reported =
            assertIs<ReportPaymentResult.Updated>(
                h.paymentService.report(
                    retry.payment.id,
                    "u-buyer-1",
                    ReportPaymentRequest(ReportedUpiResult.SUCCESS, upiTransactionRef = "UTR998877"),
                ),
            ).payment
        assertEquals(PaymentStatus.PAYMENT_REPORTED, reported.status)
        assertEquals("UTR998877", reported.upiTransactionRef)
    }

    @Test
    fun reportIsIdempotentNeverDowngradesValidatesLengthsAndNeverUnlocksPrepareBeforeVerify() {
        val h = newHarness()
        val order = h.placeTwoMasalaDosas()
        h.approve(order.id)
        val attempt = assertIs<CreatePaymentResult.Created>(h.paymentService.createAttempt(order.id, "u-buyer-1")).payment

        // Oversized fields rejected.
        assertIs<ReportPaymentResult.InvalidInput>(
            h.paymentService.report(
                attempt.id,
                "u-buyer-1",
                ReportPaymentRequest(ReportedUpiResult.SUCCESS, upiTransactionRef = "x".repeat(65)),
            ),
        )
        assertIs<ReportPaymentResult.InvalidInput>(
            h.paymentService.report(
                attempt.id,
                "u-buyer-1",
                ReportPaymentRequest(ReportedUpiResult.SUCCESS, responseNote = "n".repeat(201)),
            ),
        )

        // Buyer2 cannot report or read buyer1's attempt.
        assertEquals(
            ReportPaymentResult.NotFound,
            h.paymentService.report(attempt.id, "u-buyer-2", ReportPaymentRequest(ReportedUpiResult.SUCCESS)),
        )
        assertNull(h.paymentService.latestForOrder(order.id, "u-buyer-2"))

        // Verify before report fails with NotReported.
        val beforeReport =
            assertIs<SimulateVerificationResult.NotReported>(
                h.paymentService.simulateVerification(attempt.id, "u-buyer-1"),
            )
        assertEquals(PaymentStatus.PENDING, beforeReport.status)

        // SUCCESS moves payment to PAYMENT_REPORTED, but order stays APPROVED and shop cannot prepare.
        val reported =
            assertIs<ReportPaymentResult.Updated>(
                h.paymentService.report(attempt.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.SUCCESS, "UTR1")),
            ).payment
        assertEquals(PaymentStatus.PAYMENT_REPORTED, reported.status)
        assertFalse(reported.requiresAttention)
        assertEquals(OrderStatus.APPROVED, h.orderService.getOrderForBuyer(order.id, "u-buyer-1")?.status)
        assertIs<TransitionResult.NotAllowed>(
            h.orderService.applyTransition(order.id, TransitionActor.SELLER, OrderStatus.PREPARING, actorShopId = "shop-1"),
        )

        // Duplicate SUCCESS -> Unchanged; FAILURE after SUCCESS -> Unchanged.
        val dupSuccess =
            assertIs<ReportPaymentResult.Unchanged>(
                h.paymentService.report(attempt.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.SUCCESS, "UTR2")),
            ).payment
        assertEquals(PaymentStatus.PAYMENT_REPORTED, dupSuccess.status)
        assertEquals("UTR1", dupSuccess.upiTransactionRef)

        val downgrade =
            assertIs<ReportPaymentResult.Unchanged>(
                h.paymentService.report(attempt.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.FAILURE)),
            ).payment
        assertEquals(PaymentStatus.PAYMENT_REPORTED, downgrade.status)

        // Simulate verification -> VERIFIED, order PAYMENT_CONFIRMED; repeat -> AlreadyVerified without extra audit entry.
        val verified =
            assertIs<SimulateVerificationResult.Verified>(
                h.paymentService.simulateVerification(attempt.id, "u-buyer-1"),
            ).payment
        assertEquals(PaymentStatus.VERIFIED, verified.status)
        assertEquals("SIMULATED", verified.verificationMode)
        assertEquals(OrderStatus.PAYMENT_CONFIRMED, h.orderService.getOrderForBuyer(order.id, "u-buyer-1")?.status)

        val orderStore = assertIs<InMemoryOrderStore>(h.orderService)
        val auditCountAfterVerify = orderStore.auditLogFor(order.id).size

        val verifiedAgain =
            assertIs<SimulateVerificationResult.AlreadyVerified>(
                h.paymentService.simulateVerification(attempt.id, "u-buyer-1"),
            ).payment
        assertEquals(PaymentStatus.VERIFIED, verifiedAgain.status)
        assertEquals(auditCountAfterVerify, orderStore.auditLogFor(order.id).size)

        // Prepare -> Ready -> OTP exists for buyer -> Complete -> exactly one settlement of shopPayable (16000).
        assertIs<TransitionResult.Ok>(
            h.orderService.applyTransition(order.id, TransitionActor.SELLER, OrderStatus.PREPARING, actorShopId = "shop-1"),
        )
        assertIs<TransitionResult.Ok>(
            h.orderService.applyTransition(order.id, TransitionActor.SELLER, OrderStatus.READY, actorShopId = "shop-1"),
        )
        val otp = assertNotNull(h.orderService.getOrderForBuyer(order.id, "u-buyer-1")?.otp)
        assertTrue(otp.matches(Regex("\\d{4}")))

        val completed = assertIs<CompleteResult.Completed>(h.orderService.complete(order.id, "shop-1", otp)).order
        val settlements = h.paymentService.settlementsForShop("shop-1")
        assertEquals(1, settlements.size)
        assertTrue(settlements[0].id.startsWith("set-"))
        assertEquals(order.id, settlements[0].orderId)
        assertEquals("shop-1", settlements[0].shopId)
        assertEquals(Money(16_000L), settlements[0].amount)
        assertEquals(SettlementStatus.SETTLEMENT_PENDING, settlements[0].status)
        assertEquals(emptyList(), h.paymentService.settlementsForShop("shop-2"))

        // Repeated onOrderCompleted listener event does not duplicate the settlement.
        val paymentStore = assertIs<InMemoryPaymentStore>(h.paymentService)
        paymentStore.onOrderCompleted(completed)
        assertEquals(1, h.paymentService.settlementsForShop("shop-1").size)
    }

    @Test
    fun disabledVerificationLatePaymentExpiryBeforeVerifyAndPostPaymentCancelAreHandledSafely() {
        // 1) Disabled simulated verification returns Disabled.
        val disabledHarness = newHarness(simulatedVerificationEnabled = false)
        val dOrder = disabledHarness.placeTwoMasalaDosas()
        disabledHarness.approve(dOrder.id)
        val dAttempt =
            assertIs<CreatePaymentResult.Created>(
                disabledHarness.paymentService.createAttempt(dOrder.id, "u-buyer-1"),
            ).payment
        disabledHarness.paymentService.report(dAttempt.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.SUCCESS))
        assertEquals(
            SimulateVerificationResult.Disabled,
            disabledHarness.paymentService.simulateVerification(dAttempt.id, "u-buyer-1"),
        )

        // 2) Late payment: clock advances past 300s window before SUCCESS report -> requiresAttention = true, verify blocked.
        val h = newHarness(initialMillis = 2_000_000L)
        val lateOrder = h.placeTwoMasalaDosas()
        h.approve(lateOrder.id)
        val lateAttempt =
            assertIs<CreatePaymentResult.Created>(h.paymentService.createAttempt(lateOrder.id, "u-buyer-1")).payment

        h.clock.advanceBy(300_000L)
        val lateReported =
            assertIs<ReportPaymentResult.Updated>(
                h.paymentService.report(lateAttempt.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.SUCCESS, "UTR-LATE")),
            ).payment
        assertEquals(PaymentStatus.PAYMENT_REPORTED, lateReported.status)
        assertTrue(lateReported.requiresAttention)

        val lateVerify =
            assertIs<SimulateVerificationResult.OrderNotPayable>(
                h.paymentService.simulateVerification(lateAttempt.id, "u-buyer-1"),
            )
        assertEquals(OrderStatus.PAYMENT_TIMED_OUT, lateVerify.orderStatus)
        assertEquals(OrderStatus.PAYMENT_TIMED_OUT, h.orderService.getOrderForBuyer(lateOrder.id, "u-buyer-1")?.status)

        // 3) Expiry between report and verify -> OrderNotPayable + requiresAttention = true.
        val midOrder = h.placeTwoMasalaDosas()
        h.approve(midOrder.id)
        val midAttempt =
            assertIs<CreatePaymentResult.Created>(h.paymentService.createAttempt(midOrder.id, "u-buyer-1")).payment
        val midReported =
            assertIs<ReportPaymentResult.Updated>(
                h.paymentService.report(midAttempt.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.SUCCESS)),
            ).payment
        assertFalse(midReported.requiresAttention)

        h.clock.advanceBy(300_000L)
        val midVerify =
            assertIs<SimulateVerificationResult.OrderNotPayable>(
                h.paymentService.simulateVerification(midAttempt.id, "u-buyer-1"),
            )
        assertEquals(OrderStatus.PAYMENT_TIMED_OUT, midVerify.orderStatus)
        assertTrue(assertNotNull(h.paymentService.latestForOrder(midOrder.id, "u-buyer-1")).requiresAttention)

        // 4) Shop cancel after payment -> payment moves to REFUND_PENDING.
        val cancelOrder = h.placeTwoMasalaDosas()
        h.approve(cancelOrder.id)
        val cancelAttempt =
            assertIs<CreatePaymentResult.Created>(h.paymentService.createAttempt(cancelOrder.id, "u-buyer-1")).payment
        h.paymentService.report(cancelAttempt.id, "u-buyer-1", ReportPaymentRequest(ReportedUpiResult.SUCCESS))
        assertIs<SimulateVerificationResult.Verified>(
            h.paymentService.simulateVerification(cancelAttempt.id, "u-buyer-1"),
        )
        assertIs<TransitionResult.Ok>(
            h.orderService.applyTransition(cancelOrder.id, TransitionActor.SELLER, OrderStatus.CANCELLED, actorShopId = "shop-1"),
        )
        assertEquals(
            PaymentStatus.REFUND_PENDING,
            h.paymentService.latestForOrder(cancelOrder.id, "u-buyer-1")?.status,
        )
    }
}

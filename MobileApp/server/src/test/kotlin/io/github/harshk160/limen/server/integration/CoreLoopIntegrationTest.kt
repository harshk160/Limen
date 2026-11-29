package io.github.harshk160.limen.server.integration

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderListSection
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.domain.listSection
import io.github.harshk160.limen.core.dto.CompleteOrderRequest
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.FakeClock
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.limenModule
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreLoopIntegrationTest {
    private val testConfig =
        ServerConfig(
            jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
            passwordIterations = 1_000,
            demoPassword = "test-demo-password",
            expiryJobIntervalMillis = 0L,
            platformUpiId = "limen.campus@okaxis",
            platformPayeeName = "Limen Campus",
            simulatedVerificationEnabled = true,
        )

    private suspend fun HttpClient.loginToken(email: String): String {
        val response =
            post("/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(LoginRequest(email, testConfig.demoPassword)))
            }
        assertEquals(HttpStatusCode.OK, response.status)
        return Json.decodeFromString<LoginResponse>(response.bodyAsText()).token
    }

    @Test
    fun fullCoreLoopPlaceApprovePayVerifyPrepareReadyOtpCompleteAndSettle() = testApplication {
        val clock = FakeClock(initialMillis = 1_700_000_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val shopToken = client.loginToken("shop1@limen.demo")

        // 1) Buyer places 2 x Masala Dosa (8000 paise each) at shop-1.
        val placeResp =
            client.post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        PlaceOrderRequest(
                            shopId = "shop-1",
                            items = listOf(OrderItemRequest(menuItemId = "shop-1-item-2", quantity = 2)),
                        ),
                    ),
                )
            }
        assertEquals(HttpStatusCode.Created, placeResp.status)
        val placedOrder = Json.decodeFromString<OrderDto>(placeResp.bodyAsText())
        assertEquals(OrderStatus.CREATED, placedOrder.status)
        assertEquals(Money(16_000L), placedOrder.amounts.subtotal)
        assertEquals(Money(800L), placedOrder.amounts.platformCommission)
        assertEquals(Money(16_800L), placedOrder.amounts.customerPays)
        assertEquals(Money(16_000L), placedOrder.amounts.shopPayable)

        // 2) Shop lists orders and sees the new order as CREATED.
        val shopListInitial =
            Json.decodeFromString<List<OrderDto>>(
                client.get("/shop/orders") {
                    header(HttpHeaders.Authorization, "Bearer $shopToken")
                }.bodyAsText(),
            )
        assertEquals(1, shopListInitial.size)
        assertEquals(placedOrder.id, shopListInitial[0].id)
        assertEquals(OrderStatus.CREATED, shopListInitial[0].status)

        // 3) Shop approves the order.
        clock.advanceBy(10_000L)
        val approveResp =
            client.post("/shop/orders/${placedOrder.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
            }
        assertEquals(HttpStatusCode.OK, approveResp.status)
        assertEquals(OrderStatus.APPROVED, Json.decodeFromString<OrderDto>(approveResp.bodyAsText()).status)

        // 4) Buyer creates a payment attempt (201; 16800 paise; payee from config).
        val createPayResp =
            client.post("/orders/${placedOrder.id}/payments") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.Created, createPayResp.status)
        val createdPay = Json.decodeFromString<CreatePaymentResponse>(createPayResp.bodyAsText())
        assertEquals(PaymentStatus.PENDING, createdPay.payment.status)
        assertEquals(Money(16_800L), createdPay.payment.amount)
        assertEquals("SIMULATED", createdPay.payment.verificationMode)
        assertEquals(Money(16_800L), createdPay.instructions.amount)
        assertEquals(testConfig.platformUpiId, createdPay.instructions.payeeUpiId)
        assertEquals(testConfig.platformPayeeName, createdPay.instructions.payeeName)

        // 5) Buyer reports SUCCESS -> payment is PAYMENT_REPORTED, order stays APPROVED, shop prepare is 409.
        val reportResp =
            client.post("/payments/${createdPay.payment.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        ReportPaymentRequest(
                            result = ReportedUpiResult.SUCCESS,
                            upiTransactionRef = "UTR-LOOP-001",
                        ),
                    ),
                )
            }
        assertEquals(HttpStatusCode.OK, reportResp.status)
        val reportedPay = Json.decodeFromString<PaymentDto>(reportResp.bodyAsText())
        assertEquals(PaymentStatus.PAYMENT_REPORTED, reportedPay.status)
        assertFalse(reportedPay.requiresAttention)

        val orderBeforeVerify =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${placedOrder.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(OrderStatus.APPROVED, orderBeforeVerify.status)

        val prematurePrepare =
            client.post("/shop/orders/${placedOrder.id}/prepare") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
            }
        assertEquals(HttpStatusCode.Conflict, prematurePrepare.status)
        assertEquals("INVALID_TRANSITION", Json.decodeFromString<ErrorResponse>(prematurePrepare.bodyAsText()).code)

        // 6) Buyer triggers simulated verification -> payment VERIFIED, buyer sees order PAYMENT_CONFIRMED.
        clock.advanceBy(5_000L)
        val verifyResp =
            client.post("/payments/${createdPay.payment.id}/simulate-verification") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.OK, verifyResp.status)
        assertEquals(PaymentStatus.VERIFIED, Json.decodeFromString<PaymentDto>(verifyResp.bodyAsText()).status)

        val orderAfterVerify =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${placedOrder.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(OrderStatus.PAYMENT_CONFIRMED, orderAfterVerify.status)
        assertNull(orderAfterVerify.otp)

        // 7) Shop prepares, then marks ready.
        val prepareResp =
            client.post("/shop/orders/${placedOrder.id}/prepare") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
            }
        assertEquals(HttpStatusCode.OK, prepareResp.status)
        assertEquals(OrderStatus.PREPARING, Json.decodeFromString<OrderDto>(prepareResp.bodyAsText()).status)

        val readyResp =
            client.post("/shop/orders/${placedOrder.id}/ready") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
            }
        assertEquals(HttpStatusCode.OK, readyResp.status)
        assertEquals(OrderStatus.READY, Json.decodeFromString<OrderDto>(readyResp.bodyAsText()).status)

        // 8) Buyer GET shows 4-digit OTP; shop's order list hides OTP.
        val buyerReadyOrder =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${placedOrder.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        val otp = assertNotNull(buyerReadyOrder.otp)
        assertTrue(otp.matches(Regex("\\d{4}")), "Expected 4-digit OTP, got $otp")

        val shopListWhenReady =
            Json.decodeFromString<List<OrderDto>>(
                client.get("/shop/orders") {
                    header(HttpHeaders.Authorization, "Bearer $shopToken")
                }.bodyAsText(),
            )
        assertEquals(1, shopListWhenReady.size)
        assertNull(shopListWhenReady[0].otp)

        // 9) Shop tries a wrong OTP (400 INVALID_OTP), then completes with the correct OTP (200 COMPLETED).
        val wrongOtp = if (otp == "0000") "9999" else "0000"
        val wrongResp =
            client.post("/shop/orders/${placedOrder.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(CompleteOrderRequest(wrongOtp)))
            }
        assertEquals(HttpStatusCode.BadRequest, wrongResp.status)
        assertEquals("INVALID_OTP", Json.decodeFromString<ErrorResponse>(wrongResp.bodyAsText()).code)

        val completeResp =
            client.post("/shop/orders/${placedOrder.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(CompleteOrderRequest(otp)))
            }
        assertEquals(HttpStatusCode.OK, completeResp.status)
        assertEquals(OrderStatus.COMPLETED, Json.decodeFromString<OrderDto>(completeResp.bodyAsText()).status)

        // 10) Shop settlements show one 16000-paise SETTLEMENT_PENDING record.
        val settlementsResp =
            client.get("/shop/settlements") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
            }
        assertEquals(HttpStatusCode.OK, settlementsResp.status)
        val settlements = Json.decodeFromString<List<SettlementDto>>(settlementsResp.bodyAsText())
        assertEquals(1, settlements.size)
        assertEquals(placedOrder.id, settlements[0].orderId)
        assertEquals("shop-1", settlements[0].shopId)
        assertEquals(Money(16_000L), settlements[0].amount)
        assertEquals(SettlementStatus.SETTLEMENT_PENDING, settlements[0].status)

        // 11) Buyer's order maps to OrderListSection.COMPLETED.
        val finalBuyerOrder =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${placedOrder.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(OrderStatus.COMPLETED, finalBuyerOrder.status)
        assertEquals(OrderListSection.COMPLETED, finalBuyerOrder.status.listSection())
        assertNull(finalBuyerOrder.otp)
    }
}

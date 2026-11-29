package io.github.harshk160.limen.server.integration

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderListSection
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.listSection
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class EdgeCaseIntegrationTest {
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

    private suspend fun HttpClient.placeDosaOrder(buyerToken: String): OrderDto {
        val resp =
            post("/orders") {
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
        assertEquals(HttpStatusCode.Created, resp.status)
        return Json.decodeFromString<OrderDto>(resp.bodyAsText())
    }

    @Test
    fun approvalTimeoutBlocksPaymentCreation() = testApplication {
        val clock = FakeClock(initialMillis = 1_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val order = client.placeDosaOrder(buyerToken)

        clock.advanceBy(180_000L)

        val fetched =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${order.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(OrderStatus.APPROVAL_TIMED_OUT, fetched.status)
        assertEquals(OrderListSection.TIMED_OUT, fetched.status.listSection())

        val payResp =
            client.post("/orders/${order.id}/payments") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.Conflict, payResp.status)
        assertEquals("ORDER_NOT_PAYABLE", Json.decodeFromString<ErrorResponse>(payResp.bodyAsText()).code)
    }

    @Test
    fun paymentTimeoutBlocksPaymentCreation() = testApplication {
        val clock = FakeClock(initialMillis = 2_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val shopToken = client.loginToken("shop1@limen.demo")
        val order = client.placeDosaOrder(buyerToken)

        assertEquals(
            HttpStatusCode.OK,
            client.post("/shop/orders/${order.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
            }.status,
        )

        clock.advanceBy(300_000L)

        val fetched =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${order.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(OrderStatus.PAYMENT_TIMED_OUT, fetched.status)
        assertEquals(OrderListSection.TIMED_OUT, fetched.status.listSection())

        val payResp =
            client.post("/orders/${order.id}/payments") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.Conflict, payResp.status)
        assertEquals("ORDER_NOT_PAYABLE", Json.decodeFromString<ErrorResponse>(payResp.bodyAsText()).code)
    }

    @Test
    fun latePaymentAfterTimeoutFlagsRequiresAttentionAndRejectsVerification() = testApplication {
        val clock = FakeClock(initialMillis = 3_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val shopToken = client.loginToken("shop1@limen.demo")
        val order = client.placeDosaOrder(buyerToken)

        assertEquals(
            HttpStatusCode.OK,
            client.post("/shop/orders/${order.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shopToken")
            }.status,
        )

        val createdPay =
            Json.decodeFromString<CreatePaymentResponse>(
                client.post("/orders/${order.id}/payments") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            ).payment

        // Advance past the 300s payment window before the buyer reports SUCCESS.
        clock.advanceBy(300_000L)

        val reportResp =
            client.post("/payments/${createdPay.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        ReportPaymentRequest(
                            result = ReportedUpiResult.SUCCESS,
                            upiTransactionRef = "UTR-LATE-999",
                        ),
                    ),
                )
            }
        assertEquals(HttpStatusCode.OK, reportResp.status)
        val reportedPay = Json.decodeFromString<PaymentDto>(reportResp.bodyAsText())
        assertEquals(PaymentStatus.PAYMENT_REPORTED, reportedPay.status)
        assertTrue(reportedPay.requiresAttention)

        val verifyResp =
            client.post("/payments/${createdPay.id}/simulate-verification") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.Conflict, verifyResp.status)
        assertEquals("ORDER_NOT_PAYABLE", Json.decodeFromString<ErrorResponse>(verifyResp.bodyAsText()).code)

        val orderAfter =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${order.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(OrderStatus.PAYMENT_TIMED_OUT, orderAfter.status)
    }

    @Test
    fun duplicatePaymentReportIsIdempotent() = testApplication {
        val clock = FakeClock(initialMillis = 4_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val shopToken = client.loginToken("shop1@limen.demo")
        val order = client.placeDosaOrder(buyerToken)

        client.post("/shop/orders/${order.id}/approve") {
            header(HttpHeaders.Authorization, "Bearer $shopToken")
        }
        val attempt =
            Json.decodeFromString<CreatePaymentResponse>(
                client.post("/orders/${order.id}/payments") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            ).payment

        val firstResp =
            client.post("/payments/${attempt.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS, upiTransactionRef = "UTR-1")))
            }
        assertEquals(HttpStatusCode.OK, firstResp.status)
        val firstPay = Json.decodeFromString<PaymentDto>(firstResp.bodyAsText())
        assertEquals(PaymentStatus.PAYMENT_REPORTED, firstPay.status)

        clock.advanceBy(2_000L)
        val secondResp =
            client.post("/payments/${attempt.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS, upiTransactionRef = "UTR-2")))
            }
        assertEquals(HttpStatusCode.OK, secondResp.status)
        val secondPay = Json.decodeFromString<PaymentDto>(secondResp.bodyAsText())
        assertEquals(PaymentStatus.PAYMENT_REPORTED, secondPay.status)
        assertEquals(firstPay, secondPay)
    }

    @Test
    fun buyerCanReorderSameItemsAfterTimeout() = testApplication {
        val clock = FakeClock(initialMillis = 5_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val timedOutOrder = client.placeDosaOrder(buyerToken)

        clock.advanceBy(180_000L)
        val expired =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${timedOutOrder.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(OrderStatus.APPROVAL_TIMED_OUT, expired.status)

        val reorder = client.placeDosaOrder(buyerToken)
        assertNotEquals(timedOutOrder.id, reorder.id)
        assertEquals(OrderStatus.CREATED, reorder.status)
        assertEquals(timedOutOrder.lines, reorder.lines)
        assertEquals(timedOutOrder.amounts, reorder.amounts)
    }
}

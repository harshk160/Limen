package io.github.harshk160.limen.server.payments

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.CompleteOrderRequest
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.FakeClock
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.auth.JwtService
import io.github.harshk160.limen.server.auth.authRoutes
import io.github.harshk160.limen.server.auth.installJwtAuth
import io.github.harshk160.limen.server.limenModule
import io.github.harshk160.limen.server.orders.createOrderService
import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.shops.api.UpdateStatusResult
import io.github.harshk160.limen.server.users.createUserService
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
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PaymentRoutesTest {
    private fun testConfig(simulatedVerificationEnabled: Boolean = true): ServerConfig = ServerConfig(
        jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
        passwordIterations = 1_000,
        demoPassword = "test-demo-password",
        expiryJobIntervalMillis = 0L,
        platformUpiId = "limen.demo@okaxis",
        platformPayeeName = "Limen Campus",
        simulatedVerificationEnabled = simulatedVerificationEnabled,
    )

    private suspend fun HttpClient.loginToken(
        email: String,
        password: String = "test-demo-password",
    ): String {
        val response =
            post("/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(LoginRequest(email, password)))
            }
        assertEquals(HttpStatusCode.OK, response.status)
        return Json.decodeFromString<LoginResponse>(response.bodyAsText()).token
    }

    private suspend fun HttpClient.placeOrder(buyerToken: String): OrderDto {
        val resp =
            post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-2", 2)))))
            }
        assertEquals(HttpStatusCode.Created, resp.status)
        return Json.decodeFromString<OrderDto>(resp.bodyAsText())
    }

    @Test
    fun allPaymentAndSettlementRoutesEnforceAuthAndRoleGuards() = testApplication {
        application { limenModule(testConfig()) }

        val reportBody = Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS))
        val unauthResponses =
            listOf(
                client.post("/orders/ord-1/payments"),
                client.get("/orders/ord-1/payment"),
                client.post("/payments/pay-1/report") {
                    contentType(ContentType.Application.Json)
                    setBody(reportBody)
                },
                client.post("/payments/pay-1/simulate-verification"),
                client.get("/shop/settlements"),
            )
        for (response in unauthResponses) {
            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals("UNAUTHORIZED", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val sellerToken = client.loginToken("shop1@limen.demo")

        val sellerOnBuyerRoutes =
            listOf(
                client.post("/orders/ord-1/payments") { header(HttpHeaders.Authorization, "Bearer $sellerToken") },
                client.get("/orders/ord-1/payment") { header(HttpHeaders.Authorization, "Bearer $sellerToken") },
                client.post("/payments/pay-1/report") {
                    header(HttpHeaders.Authorization, "Bearer $sellerToken")
                    contentType(ContentType.Application.Json)
                    setBody(reportBody)
                },
                client.post("/payments/pay-1/simulate-verification") {
                    header(HttpHeaders.Authorization, "Bearer $sellerToken")
                },
            )
        for (response in sellerOnBuyerRoutes) {
            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals("FORBIDDEN", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }

        val buyerOnSellerRoute =
            client.get("/shop/settlements") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.Forbidden, buyerOnSellerRoute.status)
        assertEquals("FORBIDDEN", Json.decodeFromString<ErrorResponse>(buyerOnSellerRoute.bodyAsText()).code)
    }

    @Test
    fun paymentEndpointsReturnExpectedStatusesErrorCodesAndBuyerIsolation() = testApplication {
        val clock = FakeClock(initialMillis = 1_000_000L)
        application { limenModule(testConfig(), clock) }

        val buyer1Token = client.loginToken("buyer1@limen.demo")
        val buyer2Token = client.loginToken("buyer2@limen.demo")
        val shop1Token = client.loginToken("shop1@limen.demo")

        val order = client.placeOrder(buyer1Token)

        // Create before approval -> 409 ORDER_NOT_PAYABLE mentioning CREATED.
        val unapprovedCreate =
            client.post("/orders/${order.id}/payments") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.Conflict, unapprovedCreate.status)
        val unapprovedErr = Json.decodeFromString<ErrorResponse>(unapprovedCreate.bodyAsText())
        assertEquals("ORDER_NOT_PAYABLE", unapprovedErr.code)
        assertTrue(unapprovedErr.message.contains("CREATED"))

        // GET /orders/{id}/payment before any attempt -> 404.
        assertEquals(
            HttpStatusCode.NotFound,
            client.get("/orders/${order.id}/payment") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }.status,
        )

        // Seller approves -> buyer1 creates payment (201), repeat create returns 200 Existing.
        assertEquals(
            HttpStatusCode.OK,
            client.post("/shop/orders/${order.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }.status,
        )

        val createdResp =
            client.post("/orders/${order.id}/payments") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.Created, createdResp.status)
        val created = Json.decodeFromString<CreatePaymentResponse>(createdResp.bodyAsText())
        assertEquals(PaymentStatus.PENDING, created.payment.status)
        assertEquals(Money(16_800L), created.payment.amount)
        assertEquals("limen.demo@okaxis", created.instructions.payeeUpiId)
        assertEquals("Limen Campus", created.instructions.payeeName)

        val existingResp =
            client.post("/orders/${order.id}/payments") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.OK, existingResp.status)
        assertEquals(created.payment.id, Json.decodeFromString<CreatePaymentResponse>(existingResp.bodyAsText()).payment.id)

        // Buyer2 cannot create, read, report, or simulate verification on buyer1's order/attempt (all 404).
        assertEquals(
            HttpStatusCode.NotFound,
            client.post("/orders/${order.id}/payments") { header(HttpHeaders.Authorization, "Bearer $buyer2Token") }.status,
        )
        assertEquals(
            HttpStatusCode.NotFound,
            client.get("/orders/${order.id}/payment") { header(HttpHeaders.Authorization, "Bearer $buyer2Token") }.status,
        )
        assertEquals(
            HttpStatusCode.NotFound,
            client.post("/payments/${created.payment.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyer2Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS)))
            }.status,
        )
        assertEquals(
            HttpStatusCode.NotFound,
            client.post("/payments/${created.payment.id}/simulate-verification") {
                header(HttpHeaders.Authorization, "Bearer $buyer2Token")
            }.status,
        )

        // Simulate verification before report -> 409 NOT_REPORTED.
        val notReportedResp =
            client.post("/payments/${created.payment.id}/simulate-verification") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.Conflict, notReportedResp.status)
        assertEquals("NOT_REPORTED", Json.decodeFromString<ErrorResponse>(notReportedResp.bodyAsText()).code)

        // Report validation errors: oversized ref (>64), oversized note (>200), malformed JSON -> 400.
        val longRefResp =
            client.post("/payments/${created.payment.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS, upiTransactionRef = "a".repeat(65))))
            }
        assertEquals(HttpStatusCode.BadRequest, longRefResp.status)

        val longNoteResp =
            client.post("/payments/${created.payment.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS, responseNote = "n".repeat(201))))
            }
        assertEquals(HttpStatusCode.BadRequest, longNoteResp.status)

        val malformedResp =
            client.post("/payments/${created.payment.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
                contentType(ContentType.Application.Json)
                setBody("{bad")
            }
        assertEquals(HttpStatusCode.BadRequest, malformedResp.status)
        assertEquals("BAD_REQUEST", Json.decodeFromString<ErrorResponse>(malformedResp.bodyAsText()).code)

        // Report NO_RESPONSE -> 200 UNKNOWN, then createAttempt -> 409 PAYMENT_ATTEMPT_IN_PROGRESS.
        val unknownResp =
            client.post("/payments/${created.payment.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.NO_RESPONSE)))
            }
        assertEquals(HttpStatusCode.OK, unknownResp.status)
        assertEquals(PaymentStatus.UNKNOWN, Json.decodeFromString<PaymentDto>(unknownResp.bodyAsText()).status)

        val inProgressResp =
            client.post("/orders/${order.id}/payments") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.Conflict, inProgressResp.status)
        val inProgressErr = Json.decodeFromString<ErrorResponse>(inProgressResp.bodyAsText())
        assertEquals("PAYMENT_ATTEMPT_IN_PROGRESS", inProgressErr.code)
        assertEquals(
            "A previous attempt may still be processing; check your bank app before retrying",
            inProgressErr.message,
        )

        // Report SUCCESS -> 200 PAYMENT_REPORTED; GET /orders/{id}/payment matches.
        val reportedResp =
            client.post("/payments/${created.payment.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS, upiTransactionRef = "UTR-42")))
            }
        assertEquals(HttpStatusCode.OK, reportedResp.status)
        assertEquals(PaymentStatus.PAYMENT_REPORTED, Json.decodeFromString<PaymentDto>(reportedResp.bodyAsText()).status)

        val latestResp =
            client.get("/orders/${order.id}/payment") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.OK, latestResp.status)
        val latest = Json.decodeFromString<PaymentDto>(latestResp.bodyAsText())
        assertEquals(created.payment.id, latest.id)
        assertEquals("UTR-42", latest.upiTransactionRef)

        // Simulate verification -> 200 VERIFIED, repeat -> 200 VERIFIED.
        val verifyResp =
            client.post("/payments/${created.payment.id}/simulate-verification") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.OK, verifyResp.status)
        assertEquals(PaymentStatus.VERIFIED, Json.decodeFromString<PaymentDto>(verifyResp.bodyAsText()).status)

        val verifyRepeat =
            client.post("/payments/${created.payment.id}/simulate-verification") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.OK, verifyRepeat.status)
        assertEquals(PaymentStatus.VERIFIED, Json.decodeFromString<PaymentDto>(verifyRepeat.bodyAsText()).status)
    }

    @Test
    fun disabledSimulatedVerificationReturnsForbiddenAndSettlementsAreScopedToOwningSeller() = testApplication {
        // 1) Disabled verification -> 403 VERIFICATION_DISABLED.
        testApplication {
            application { limenModule(testConfig(simulatedVerificationEnabled = false)) }
            val buyerToken = client.loginToken("buyer1@limen.demo")
            val shop1Token = client.loginToken("shop1@limen.demo")
            val order = client.placeOrder(buyerToken)
            client.post("/shop/orders/${order.id}/approve") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
            val attempt =
                Json.decodeFromString<CreatePaymentResponse>(
                    client.post("/orders/${order.id}/payments") {
                        header(HttpHeaders.Authorization, "Bearer $buyerToken")
                    }.bodyAsText(),
                ).payment
            client.post("/payments/${attempt.id}/report") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS)))
            }
            val disabledResp =
                client.post("/payments/${attempt.id}/simulate-verification") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }
            assertEquals(HttpStatusCode.Forbidden, disabledResp.status)
            assertEquals("VERIFICATION_DISABLED", Json.decodeFromString<ErrorResponse>(disabledResp.bodyAsText()).code)
        }

        // 2) Settlements are visible only to the owning seller.
        application { limenModule(testConfig(simulatedVerificationEnabled = true)) }
        val buyerToken = client.loginToken("buyer1@limen.demo")
        val shop1Token = client.loginToken("shop1@limen.demo")
        val shop2Token = client.loginToken("shop2@limen.demo")

        val order = client.placeOrder(buyerToken)
        client.post("/shop/orders/${order.id}/approve") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
        val attempt =
            Json.decodeFromString<CreatePaymentResponse>(
                client.post("/orders/${order.id}/payments") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            ).payment
        client.post("/payments/${attempt.id}/report") {
            header(HttpHeaders.Authorization, "Bearer $buyerToken")
            contentType(ContentType.Application.Json)
            setBody(Json.encodeToString(ReportPaymentRequest(ReportedUpiResult.SUCCESS)))
        }
        client.post("/payments/${attempt.id}/simulate-verification") {
            header(HttpHeaders.Authorization, "Bearer $buyerToken")
        }
        client.post("/shop/orders/${order.id}/prepare") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
        client.post("/shop/orders/${order.id}/ready") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
        val otp =
            assertNotNull(
                Json.decodeFromString<OrderDto>(
                    client.get("/orders/${order.id}") {
                        header(HttpHeaders.Authorization, "Bearer $buyerToken")
                    }.bodyAsText(),
                ).otp,
            )
        val completedResp =
            client.post("/shop/orders/${order.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(CompleteOrderRequest(otp)))
            }
        assertEquals(HttpStatusCode.OK, completedResp.status)
        assertEquals(OrderStatus.COMPLETED, Json.decodeFromString<OrderDto>(completedResp.bodyAsText()).status)

        val shop1Settlements =
            Json.decodeFromString<List<SettlementDto>>(
                client.get("/shop/settlements") {
                    header(HttpHeaders.Authorization, "Bearer $shop1Token")
                }.bodyAsText(),
            )
        assertEquals(1, shop1Settlements.size)
        assertEquals(order.id, shop1Settlements[0].orderId)
        assertEquals(Money(16_000L), shop1Settlements[0].amount)
        assertEquals(SettlementStatus.SETTLEMENT_PENDING, shop1Settlements[0].status)

        val shop2Settlements =
            Json.decodeFromString<List<SettlementDto>>(
                client.get("/shop/settlements") {
                    header(HttpHeaders.Authorization, "Bearer $shop2Token")
                }.bodyAsText(),
            )
        assertEquals(emptyList(), shop2Settlements)
    }

    @Test
    fun sellerWithoutShopReceivesNotFoundOnSettlementsRoute() = testApplication {
        val emptyShopService =
            object : ShopService {
                override fun listShops(): List<ShopDto> = emptyList()

                override fun getShop(id: String): ShopDto? = null

                override fun menuFor(shopId: String): List<MenuItemDto>? = null

                override fun findMenuItem(
                    shopId: String,
                    itemId: String,
                ): MenuItemDto? = null

                override fun shopOwnedBy(userId: String): ShopDto? = null

                override fun updateStatus(
                    shopId: String,
                    requesterUserId: String,
                    status: ShopStatus,
                ): UpdateStatusResult = UpdateStatusResult.NotFound
            }

        val cfg = testConfig()
        application {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            val clock = FakeClock()
            val userService = createUserService(cfg.passwordIterations, cfg.demoPassword)
            val jwtService = JwtService(cfg)
            val orderService = createOrderService(emptyShopService, userService, clock, cfg.timeoutPolicy)
            val paymentService = createPaymentService(orderService, cfg, clock)
            installJwtAuth(jwtService, userService)
            authRoutes(userService, jwtService)
            paymentsModule(paymentService, emptyShopService)
        }

        val sellerToken = client.loginToken("shop1@limen.demo")
        val resp =
            client.get("/shop/settlements") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
            }
        assertEquals(HttpStatusCode.NotFound, resp.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(resp.bodyAsText()).code)
    }
}

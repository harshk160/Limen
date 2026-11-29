package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.CompleteOrderRequest
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.server.AppContainer
import io.github.harshk160.limen.server.FakeClock
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.auth.JwtService
import io.github.harshk160.limen.server.auth.authRoutes
import io.github.harshk160.limen.server.auth.installJwtAuth
import io.github.harshk160.limen.server.limenModule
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShopOrderRoutesTest {
    private val testConfig =
        ServerConfig(
            jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
            passwordIterations = 1_000,
            demoPassword = "test-demo-password",
            expiryJobIntervalMillis = 0L,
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

    private suspend fun HttpClient.placeOrder(
        buyerToken: String,
        shopId: String = "shop-1",
        itemId: String = "shop-1-item-1",
    ): OrderDto {
        val resp =
            post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(PlaceOrderRequest(shopId, listOf(OrderItemRequest(itemId, 1)))))
            }
        assertEquals(HttpStatusCode.Created, resp.status)
        return Json.decodeFromString<OrderDto>(resp.bodyAsText())
    }

    @Test
    fun unauthenticatedAndBuyerRequestsToShopOrderRoutesAreRejected() = testApplication {
        application { limenModule(testConfig) }

        val completeBody = Json.encodeToString(CompleteOrderRequest("1234"))
        val unauthResponses =
            listOf(
                client.get("/shop/orders"),
                client.post("/shop/orders/ord-1/approve"),
                client.post("/shop/orders/ord-1/reject"),
                client.post("/shop/orders/ord-1/prepare"),
                client.post("/shop/orders/ord-1/ready"),
                client.post("/shop/orders/ord-1/cancel"),
                client.post("/shop/orders/ord-1/complete") {
                    contentType(ContentType.Application.Json)
                    setBody(completeBody)
                },
            )
        for (response in unauthResponses) {
            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals("UNAUTHORIZED", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val buyerResponses =
            listOf(
                client.get("/shop/orders") { header(HttpHeaders.Authorization, "Bearer $buyerToken") },
                client.post("/shop/orders/ord-1/approve") { header(HttpHeaders.Authorization, "Bearer $buyerToken") },
                client.post("/shop/orders/ord-1/reject") { header(HttpHeaders.Authorization, "Bearer $buyerToken") },
                client.post("/shop/orders/ord-1/prepare") { header(HttpHeaders.Authorization, "Bearer $buyerToken") },
                client.post("/shop/orders/ord-1/ready") { header(HttpHeaders.Authorization, "Bearer $buyerToken") },
                client.post("/shop/orders/ord-1/cancel") { header(HttpHeaders.Authorization, "Bearer $buyerToken") },
                client.post("/shop/orders/ord-1/complete") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                    contentType(ContentType.Application.Json)
                    setBody(completeBody)
                },
            )
        for (response in buyerResponses) {
            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals("FORBIDDEN", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }
    }

    @Test
    fun shopIsolationListOrderApproveRejectIdempotencyAndUnpaidPrepareGuard() = testApplication {
        val clock = FakeClock(initialMillis = 1_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val shop1Token = client.loginToken("shop1@limen.demo")
        val shop2Token = client.loginToken("shop2@limen.demo")

        val order1 = client.placeOrder(buyerToken, shopId = "shop-1", itemId = "shop-1-item-1")
        clock.advanceBy(5_000L)
        val order2 = client.placeOrder(buyerToken, shopId = "shop-1", itemId = "shop-1-item-2")

        // Shop1 sees its orders newest first; Shop2 sees none and cannot mutate Shop1's orders (404).
        val shop1ListResp =
            client.get("/shop/orders") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.OK, shop1ListResp.status)
        val shop1List = Json.decodeFromString<List<OrderDto>>(shop1ListResp.bodyAsText())
        assertEquals(listOf(order2.id, order1.id), shop1List.map { it.id })

        val shop2ListResp =
            client.get("/shop/orders") {
                header(HttpHeaders.Authorization, "Bearer $shop2Token")
            }
        assertEquals(emptyList(), Json.decodeFromString<List<OrderDto>>(shop2ListResp.bodyAsText()))

        val crossShopApprove =
            client.post("/shop/orders/${order1.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shop2Token")
            }
        assertEquals(HttpStatusCode.NotFound, crossShopApprove.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(crossShopApprove.bodyAsText()).code)

        // Approve twice is idempotent.
        val approve1 =
            client.post("/shop/orders/${order1.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.OK, approve1.status)
        assertEquals(OrderStatus.APPROVED, Json.decodeFromString<OrderDto>(approve1.bodyAsText()).status)

        val approve2 =
            client.post("/shop/orders/${order1.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.OK, approve2.status)
        assertEquals(OrderStatus.APPROVED, Json.decodeFromString<OrderDto>(approve2.bodyAsText()).status)

        // Cannot prepare an APPROVED (unpaid) order -> 409 INVALID_TRANSITION.
        val unpaidPrepare =
            client.post("/shop/orders/${order1.id}/prepare") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.Conflict, unpaidPrepare.status)
        assertEquals("INVALID_TRANSITION", Json.decodeFromString<ErrorResponse>(unpaidPrepare.bodyAsText()).code)

        // Seller cannot cancel an APPROVED order -> 409 INVALID_TRANSITION.
        val earlyCancel =
            client.post("/shop/orders/${order1.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.Conflict, earlyCancel.status)
        assertEquals("INVALID_TRANSITION", Json.decodeFromString<ErrorResponse>(earlyCancel.bodyAsText()).code)

        // Reject order2, then attempting to approve it -> 409 INVALID_TRANSITION.
        val rejectResp =
            client.post("/shop/orders/${order2.id}/reject") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.OK, rejectResp.status)
        assertEquals(OrderStatus.REJECTED, Json.decodeFromString<OrderDto>(rejectResp.bodyAsText()).status)

        val approveRejected =
            client.post("/shop/orders/${order2.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.Conflict, approveRejected.status)
        assertEquals("INVALID_TRANSITION", Json.decodeFromString<ErrorResponse>(approveRejected.bodyAsText()).code)
    }

    @Test
    fun fullSellerFlowOtpAttemptsLockoutAndPostPaymentCancelWorkViaHttp() = testApplication {
        val clock = FakeClock(initialMillis = 2_000_000L)
        lateinit var container: AppContainer
        application { container = limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val shop1Token = client.loginToken("shop1@limen.demo")

        // Order A: approve -> onPaymentVerified -> prepare -> ready -> 4 wrong OTPs -> correct OTP completes.
        val orderA = client.placeOrder(buyerToken)
        assertEquals(
            HttpStatusCode.OK,
            client.post("/shop/orders/${orderA.id}/approve") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }.status,
        )
        container.orderService.onPaymentVerified(orderA.id)

        // Complete before READY -> 409 INVALID_TRANSITION.
        val earlyComplete =
            client.post("/shop/orders/${orderA.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(CompleteOrderRequest("0000")))
            }
        assertEquals(HttpStatusCode.Conflict, earlyComplete.status)
        assertEquals("INVALID_TRANSITION", Json.decodeFromString<ErrorResponse>(earlyComplete.bodyAsText()).code)

        assertEquals(
            HttpStatusCode.OK,
            client.post("/shop/orders/${orderA.id}/prepare") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }.status,
        )
        val readyResp =
            client.post("/shop/orders/${orderA.id}/ready") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.OK, readyResp.status)
        val readySellerDto = Json.decodeFromString<OrderDto>(readyResp.bodyAsText())
        assertEquals(OrderStatus.READY, readySellerDto.status)
        assertNull(readySellerDto.otp)

        // Buyer retrieves the 4-digit OTP; seller list still hides it.
        val buyerReadyDto =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${orderA.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        val otpA = assertNotNull(buyerReadyDto.otp)
        assertTrue(otpA.matches(Regex("\\d{4}")))

        val shopListDtos =
            Json.decodeFromString<List<OrderDto>>(
                client.get("/shop/orders") {
                    header(HttpHeaders.Authorization, "Bearer $shop1Token")
                }.bodyAsText(),
            )
        assertTrue(shopListDtos.all { it.otp == null })

        // Malformed complete body -> 400 BAD_REQUEST.
        val malformedComplete =
            client.post("/shop/orders/${orderA.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody("{bad")
            }
        assertEquals(HttpStatusCode.BadRequest, malformedComplete.status)
        assertEquals("BAD_REQUEST", Json.decodeFromString<ErrorResponse>(malformedComplete.bodyAsText()).code)

        // 4 wrong OTP attempts -> 400 INVALID_OTP with attempts left, then correct OTP completes.
        val wrongOtpA = if (otpA == "0000") "9999" else "0000"
        for (attempt in 1..4) {
            val wrongResp =
                client.post("/shop/orders/${orderA.id}/complete") {
                    header(HttpHeaders.Authorization, "Bearer $shop1Token")
                    contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(CompleteOrderRequest(wrongOtpA)))
                }
            assertEquals(HttpStatusCode.BadRequest, wrongResp.status)
            val err = Json.decodeFromString<ErrorResponse>(wrongResp.bodyAsText())
            assertEquals("INVALID_OTP", err.code)
            assertTrue(err.message.contains("${5 - attempt}"), "Expected attempts left in: ${err.message}")
        }

        val completeResp =
            client.post("/shop/orders/${orderA.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(CompleteOrderRequest(otpA)))
            }
        assertEquals(HttpStatusCode.OK, completeResp.status)
        assertEquals(OrderStatus.COMPLETED, Json.decodeFromString<OrderDto>(completeResp.bodyAsText()).status)

        // Order B: 5th wrong OTP returns 429 OTP_LOCKED and rejects even the right OTP afterwards.
        val orderB = client.placeOrder(buyerToken)
        client.post("/shop/orders/${orderB.id}/approve") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
        container.orderService.onPaymentVerified(orderB.id)
        client.post("/shop/orders/${orderB.id}/prepare") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
        client.post("/shop/orders/${orderB.id}/ready") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
        val otpB =
            assertNotNull(
                Json.decodeFromString<OrderDto>(
                    client.get("/orders/${orderB.id}") {
                        header(HttpHeaders.Authorization, "Bearer $buyerToken")
                    }.bodyAsText(),
                ).otp,
            )
        val wrongOtpB = if (otpB == "0000") "9999" else "0000"
        repeat(4) {
            assertEquals(
                HttpStatusCode.BadRequest,
                client.post("/shop/orders/${orderB.id}/complete") {
                    header(HttpHeaders.Authorization, "Bearer $shop1Token")
                    contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(CompleteOrderRequest(wrongOtpB)))
                }.status,
            )
        }
        val fifthResp =
            client.post("/shop/orders/${orderB.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(CompleteOrderRequest(wrongOtpB)))
            }
        assertEquals(HttpStatusCode.TooManyRequests, fifthResp.status)
        assertEquals("OTP_LOCKED", Json.decodeFromString<ErrorResponse>(fifthResp.bodyAsText()).code)

        val afterLockCorrect =
            client.post("/shop/orders/${orderB.id}/complete") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(CompleteOrderRequest(otpB)))
            }
        assertEquals(HttpStatusCode.TooManyRequests, afterLockCorrect.status)
        assertEquals("OTP_LOCKED", Json.decodeFromString<ErrorResponse>(afterLockCorrect.bodyAsText()).code)

        // Order C: seller cancels PAYMENT_CONFIRMED order -> 200 CANCELLED.
        val orderC = client.placeOrder(buyerToken)
        client.post("/shop/orders/${orderC.id}/approve") { header(HttpHeaders.Authorization, "Bearer $shop1Token") }
        container.orderService.onPaymentVerified(orderC.id)
        val cancelResp =
            client.post("/shop/orders/${orderC.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.OK, cancelResp.status)
        assertEquals(OrderStatus.CANCELLED, Json.decodeFromString<OrderDto>(cancelResp.bodyAsText()).status)
    }

    @Test
    fun sellerWithoutShopReceivesNotFoundOnShopOrderRoutes() = testApplication {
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

        application {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            val userService = createUserService(testConfig.passwordIterations, testConfig.demoPassword)
            val jwtService = JwtService(testConfig)
            val orderService =
                createOrderService(
                    shopService = emptyShopService,
                    userService = userService,
                    clock = FakeClock(),
                    timeoutPolicy = testConfig.timeoutPolicy,
                )
            installJwtAuth(jwtService, userService)
            authRoutes(userService, jwtService)
            ordersModule(orderService, emptyShopService)
        }

        val sellerToken = client.loginToken("shop1@limen.demo")
        val listResp =
            client.get("/shop/orders") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
            }
        assertEquals(HttpStatusCode.NotFound, listResp.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(listResp.bodyAsText()).code)

        val approveResp =
            client.post("/shop/orders/ord-1/approve") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
            }
        assertEquals(HttpStatusCode.NotFound, approveResp.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(approveResp.bodyAsText()).code)
    }
}

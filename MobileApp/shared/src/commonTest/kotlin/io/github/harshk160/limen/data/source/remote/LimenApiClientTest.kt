package io.github.harshk160.limen.data.source.remote

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.CompleteOrderRequest
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PaymentInstructionsDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.dto.UpdateShopStatusRequest
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.content.TextContent
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LimenApiClientTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun buildClient(
        endpointStore: ServerEndpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL),
        sessionStore: SessionStore = SessionStore(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): LimenApiClient {
        val engine = MockEngine(handler)
        val httpClient = LimenHttpClientFactory.create(engine)
        return LimenApiClient(
            httpClient = httpClient,
            endpointStore = endpointStore,
            sessionStore = sessionStore,
        )
    }

    private fun sampleOrderDto(status: OrderStatus = OrderStatus.CREATED): OrderDto {
        val lines = listOf(OrderLine("shop-1-item-2", "Masala Dosa", Money(8_000L), 2))
        return OrderDto(
            id = "ord-abc123",
            shopId = "shop-1",
            shopName = "Campus Canteen",
            buyerId = "u-buyer-1",
            buyerName = "Buyer One",
            status = status,
            lines = lines,
            amounts = calculateOrderAmounts(lines),
            createdAtMillis = 1_000L,
            statusSinceMillis = 1_000L,
            serverNowMillis = 1_000L,
            approvalDeadlineMillis = if (status == OrderStatus.CREATED) 181_000L else null,
            paymentDeadlineMillis = null,
            otp = null,
        )
    }

    private fun samplePaymentDto(status: PaymentStatus = PaymentStatus.PENDING): PaymentDto = PaymentDto(
        id = "pay-123",
        orderId = "ord-abc123",
        amount = Money(16_800L),
        status = status,
        verificationMode = "SIMULATED",
        upiTransactionRef = null,
        requiresAttention = false,
        createdAtMillis = 2_000L,
        updatedAtMillis = 2_000L,
    )

    @Test
    fun errorResponseParsingFallbackAndNetworkErrorMappingWork() = runTest {
        val client =
            buildClient { request ->
                when (request.url.encodedPath) {
                    "/auth/login" ->
                        respond(
                            content = Json.encodeToString(ErrorResponse("INVALID_CREDENTIALS", "Invalid email or password")),
                            status = HttpStatusCode.Unauthorized,
                            headers = jsonHeaders,
                        )

                    "/shops" ->
                        respond(
                            content = "<html>502 Bad Gateway</html>",
                            status = HttpStatusCode.BadGateway,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
                        )

                    "/orders" -> throw IllegalStateException("Connection refused to internal host")

                    else -> error("Unexpected path: ${request.url.encodedPath}")
                }
            }

        val loginErr =
            assertFailsWith<ApiException> {
                client.login(LoginRequest("buyer1@limen.demo", "wrong"))
            }
        assertEquals(401, loginErr.statusCode)
        assertEquals("INVALID_CREDENTIALS", loginErr.code)
        assertEquals("Invalid email or password", loginErr.message)

        val htmlErr = assertFailsWith<ApiException> { client.listShops() }
        assertEquals(502, htmlErr.statusCode)
        assertEquals("HTTP_502", htmlErr.code)
        assertEquals("Unexpected server response", htmlErr.message)

        val netErr = assertFailsWith<ApiException> { client.listBuyerOrders() }
        assertEquals(0, netErr.statusCode)
        assertEquals(ApiException.CODE_NETWORK_ERROR, netErr.code)
        assertTrue(netErr.message.contains("Unable to reach the server"))
    }

    @Test
    fun unauthorizedOnAuthenticatedCallClearsSessionAndEmitsSessionExpired() = runTest {
        val sessionStore = SessionStore()
        sessionStore.signIn("jwt-abc", "u-buyer-1", "Buyer One", setOf(UserRole.BUYER))

        val client =
            buildClient(sessionStore = sessionStore) { request ->
                assertEquals("Bearer jwt-abc", request.headers[HttpHeaders.Authorization])
                respond(
                    content = Json.encodeToString(ErrorResponse("UNAUTHORIZED", "Token expired")),
                    status = HttpStatusCode.Unauthorized,
                    headers = jsonHeaders,
                )
            }

        val expiredEvents = mutableListOf<Unit>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { client.sessionExpired.toList(expiredEvents) }

        val err = assertFailsWith<ApiException> { client.listShops() }
        assertEquals(401, err.statusCode)
        assertEquals("UNAUTHORIZED", err.code)
        assertNull(sessionStore.session.value)
        assertEquals(1, expiredEvents.size)

        collectJob.cancel()
    }

    @Test
    fun changingBaseUrlImmediatelyAffectsNextRequestHost() = runTest {
        val endpointStore = ServerEndpointStore("http://localhost:8080")
        val observedUrls = mutableListOf<String>()
        val client =
            buildClient(endpointStore = endpointStore) { request ->
                observedUrls += request.url.toString()
                respond(
                    content = "[]",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders,
                )
            }

        client.listShops()
        assertTrue(endpointStore.updateBaseUrl("https://api.limen.example:9443").isSuccess)
        client.listShops()

        assertEquals(
            listOf(
                "http://localhost:8080/shops",
                "https://api.limen.example:9443/shops",
            ),
            observedUrls,
        )
    }

    @Test
    fun placeOrderSendsExactJsonPayloadAndDecodesOrderDto() = runTest {
        val sessionStore = SessionStore()
        sessionStore.signIn("buyer-jwt", "u-buyer-1", "Buyer One", setOf(UserRole.BUYER))
        val expectedRequest = PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-2", 2)))
        val expectedOrder = sampleOrderDto()

        var capturedMethod: HttpMethod? = null
        var capturedPath: String? = null
        var capturedAuth: String? = null
        var capturedBody: String? = null

        val client =
            buildClient(sessionStore = sessionStore) { request ->
                capturedMethod = request.method
                capturedPath = request.url.encodedPath
                capturedAuth = request.headers[HttpHeaders.Authorization]
                capturedBody = (request.body as TextContent).text
                respond(
                    content = Json.encodeToString(expectedOrder),
                    status = HttpStatusCode.Created,
                    headers = jsonHeaders,
                )
            }

        val decoded = client.placeOrder(expectedRequest)
        assertEquals(HttpMethod.Post, capturedMethod)
        assertEquals("/orders", capturedPath)
        assertEquals("Bearer buyer-jwt", capturedAuth)
        assertEquals(Json.encodeToString(expectedRequest), capturedBody)
        assertEquals(expectedOrder, decoded)
    }

    @Test
    fun paymentAndSellerEndpointsHitExpectedPathsAndMethods() = runTest {
        val sessionStore = SessionStore()
        sessionStore.signIn("tok-1", "u-1", "User", setOf(UserRole.BUYER, UserRole.SELLER))
        val seen = mutableListOf<Pair<HttpMethod, String>>()
        var latestCallCount = 0

        val createdPay =
            CreatePaymentResponse(
                payment = samplePaymentDto(PaymentStatus.PENDING),
                instructions =
                PaymentInstructionsDto(
                    attemptId = "pay-123",
                    orderId = "ord-abc123",
                    amount = Money(16_800L),
                    payeeUpiId = "demo@upi",
                    payeeName = "Limen",
                    transactionNote = "Limen order abc123",
                ),
            )
        val reportedPay = samplePaymentDto(PaymentStatus.PAYMENT_REPORTED)
        val verifiedPay = samplePaymentDto(PaymentStatus.VERIFIED)
        val order = sampleOrderDto(OrderStatus.APPROVED)
        val shop = ShopDto("shop-1", "Campus Canteen", "Desc", 30.7333, 76.7794, ShopStatus.RUSH, 10)
        val settlement = SettlementDto("set-1", "ord-abc123", "shop-1", Money(16_000L), SettlementStatus.SETTLEMENT_PENDING, 9_000L)

        val client =
            buildClient(sessionStore = sessionStore) { request ->
                seen += request.method to request.url.encodedPath
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Post to "/auth/login" -> {
                        assertNull(request.headers[HttpHeaders.Authorization])
                        respond(
                            Json.encodeToString(LoginResponse("tok-1", "u-1", "User", setOf(UserRole.BUYER))),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    HttpMethod.Post to "/orders/ord-abc123/payments" ->
                        respond(Json.encodeToString(createdPay), HttpStatusCode.Created, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-abc123/payment" -> {
                        latestCallCount += 1
                        if (latestCallCount == 1) {
                            respond(Json.encodeToString(ErrorResponse("NOT_FOUND", "Payment not found")), HttpStatusCode.NotFound, jsonHeaders)
                        } else {
                            respond(Json.encodeToString(verifiedPay), HttpStatusCode.OK, jsonHeaders)
                        }
                    }

                    HttpMethod.Post to "/payments/pay-123/report" ->
                        respond(Json.encodeToString(reportedPay), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/payments/pay-123/simulate-verification" ->
                        respond(Json.encodeToString(verifiedPay), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Put to "/shops/shop-1/status" ->
                        respond(Json.encodeToString(shop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(order)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-abc123/approve",
                    HttpMethod.Post to "/shop/orders/ord-abc123/reject",
                    HttpMethod.Post to "/shop/orders/ord-abc123/prepare",
                    HttpMethod.Post to "/shop/orders/ord-abc123/ready",
                    HttpMethod.Post to "/shop/orders/ord-abc123/cancel",
                    HttpMethod.Post to "/shop/orders/ord-abc123/complete",
                    -> respond(Json.encodeToString(order), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/settlements" ->
                        respond(Json.encodeToString(listOf(settlement)), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        client.login(LoginRequest("buyer1@limen.demo", "pass"))
        assertEquals(createdPay, client.createPayment("ord-abc123"))
        assertNull(client.latestPayment("ord-abc123"))
        assertEquals(reportedPay, client.reportPayment("pay-123", ReportPaymentRequest(ReportedUpiResult.SUCCESS)))
        assertEquals(verifiedPay, client.simulateVerification("pay-123"))
        assertEquals(verifiedPay, client.latestPayment("ord-abc123"))
        assertEquals(shop, client.updateShopStatus("shop-1", UpdateShopStatusRequest(ShopStatus.RUSH)))
        assertEquals(listOf(order), client.listShopOrders())
        assertEquals(order, client.approveOrder("ord-abc123"))
        assertEquals(order, client.rejectOrder("ord-abc123"))
        assertEquals(order, client.prepareOrder("ord-abc123"))
        assertEquals(order, client.readyOrder("ord-abc123"))
        assertEquals(order, client.cancelShopOrder("ord-abc123"))
        assertEquals(order, client.completeOrder("ord-abc123", CompleteOrderRequest("1234")))
        assertEquals(listOf(settlement), client.listShopSettlements())

        assertEquals(
            listOf(
                HttpMethod.Post to "/auth/login",
                HttpMethod.Post to "/orders/ord-abc123/payments",
                HttpMethod.Get to "/orders/ord-abc123/payment",
                HttpMethod.Post to "/payments/pay-123/report",
                HttpMethod.Post to "/payments/pay-123/simulate-verification",
                HttpMethod.Get to "/orders/ord-abc123/payment",
                HttpMethod.Put to "/shops/shop-1/status",
                HttpMethod.Get to "/shop/orders",
                HttpMethod.Post to "/shop/orders/ord-abc123/approve",
                HttpMethod.Post to "/shop/orders/ord-abc123/reject",
                HttpMethod.Post to "/shop/orders/ord-abc123/prepare",
                HttpMethod.Post to "/shop/orders/ord-abc123/ready",
                HttpMethod.Post to "/shop/orders/ord-abc123/cancel",
                HttpMethod.Post to "/shop/orders/ord-abc123/complete",
                HttpMethod.Get to "/shop/settlements",
            ),
            seen,
        )
    }
}

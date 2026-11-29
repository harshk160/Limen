package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.AppContainer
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
import kotlin.test.assertNull

class BuyerOrderRoutesTest {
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

    @Test
    fun unauthenticatedAndSellerRequestsToBuyerOrderRoutesAreRejected() = testApplication {
        application { limenModule(testConfig) }

        val sampleBody = Json.encodeToString(PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1))))
        val unauthResponses =
            listOf(
                client.post("/orders") {
                    contentType(ContentType.Application.Json)
                    setBody(sampleBody)
                },
                client.get("/orders"),
                client.get("/orders/ord-1"),
                client.post("/orders/ord-1/cancel"),
            )
        for (response in unauthResponses) {
            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals("UNAUTHORIZED", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }

        val sellerToken = client.loginToken("shop1@limen.demo")
        val sellerResponses =
            listOf(
                client.post("/orders") {
                    header(HttpHeaders.Authorization, "Bearer $sellerToken")
                    contentType(ContentType.Application.Json)
                    setBody(sampleBody)
                },
                client.get("/orders") { header(HttpHeaders.Authorization, "Bearer $sellerToken") },
                client.get("/orders/ord-1") { header(HttpHeaders.Authorization, "Bearer $sellerToken") },
                client.post("/orders/ord-1/cancel") { header(HttpHeaders.Authorization, "Bearer $sellerToken") },
            )
        for (response in sellerResponses) {
            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals("FORBIDDEN", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }
    }

    @Test
    fun placeOrderComputesServerPricesMergesDuplicatesAndListsNewestFirst() = testApplication {
        val clock = FakeClock(initialMillis = 1_000_000L)
        application { limenModule(testConfig, clock) }

        val buyerToken = client.loginToken("buyer1@limen.demo")

        val firstResp =
            client.post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        PlaceOrderRequest(
                            shopId = "shop-1",
                            items =
                            listOf(
                                OrderItemRequest("shop-1-item-2", 1),
                                OrderItemRequest("shop-1-item-2", 1),
                            ),
                        ),
                    ),
                )
            }
        assertEquals(HttpStatusCode.Created, firstResp.status)
        val firstOrder = Json.decodeFromString<OrderDto>(firstResp.bodyAsText())
        assertEquals(OrderStatus.CREATED, firstOrder.status)
        assertEquals(1, firstOrder.lines.size)
        assertEquals(2, firstOrder.lines[0].quantity)
        assertEquals(Money(16_000L), firstOrder.amounts.subtotal)
        assertEquals(Money(800L), firstOrder.amounts.platformCommission)
        assertEquals(Money(16_800L), firstOrder.amounts.customerPays)
        assertEquals(Money(16_000L), firstOrder.amounts.shopPayable)
        assertEquals(1_180_000L, firstOrder.approvalDeadlineMillis)
        assertNull(firstOrder.paymentDeadlineMillis)
        assertNull(firstOrder.otp)

        clock.advanceBy(5_000L)
        val secondResp =
            client.post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(PlaceOrderRequest("shop-2", listOf(OrderItemRequest("shop-2-item-1", 1)))))
            }
        assertEquals(HttpStatusCode.Created, secondResp.status)
        val secondOrder = Json.decodeFromString<OrderDto>(secondResp.bodyAsText())

        val listResp =
            client.get("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.OK, listResp.status)
        val listed = Json.decodeFromString<List<OrderDto>>(listResp.bodyAsText())
        assertEquals(listOf(secondOrder.id, firstOrder.id), listed.map { it.id })
    }

    @Test
    fun placeOrderValidationErrorsReturnExpectedStatusAndErrorCodes() = testApplication {
        application { limenModule(testConfig) }
        val buyerToken = client.loginToken("buyer1@limen.demo")

        suspend fun postRaw(body: String) = client.post("/orders") {
            header(HttpHeaders.Authorization, "Bearer $buyerToken")
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        val paused = postRaw(Json.encodeToString(PlaceOrderRequest("shop-3", listOf(OrderItemRequest("shop-3-item-1", 1)))))
        assertEquals(HttpStatusCode.Conflict, paused.status)
        assertEquals("SHOP_NOT_ACCEPTING", Json.decodeFromString<ErrorResponse>(paused.bodyAsText()).code)

        val unknownShop =
            postRaw(Json.encodeToString(PlaceOrderRequest("shop-missing", listOf(OrderItemRequest("shop-1-item-1", 1)))))
        assertEquals(HttpStatusCode.NotFound, unknownShop.status)
        assertEquals("SHOP_NOT_FOUND", Json.decodeFromString<ErrorResponse>(unknownShop.bodyAsText()).code)

        val foreignItem =
            postRaw(Json.encodeToString(PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-2-item-1", 1)))))
        assertEquals(HttpStatusCode.BadRequest, foreignItem.status)
        assertEquals("INVALID_ITEM", Json.decodeFromString<ErrorResponse>(foreignItem.bodyAsText()).code)

        val emptyItems = postRaw(Json.encodeToString(PlaceOrderRequest("shop-1", emptyList())))
        assertEquals(HttpStatusCode.BadRequest, emptyItems.status)
        assertEquals("INVALID_ITEM", Json.decodeFromString<ErrorResponse>(emptyItems.bodyAsText()).code)

        val tooManyLines =
            postRaw(Json.encodeToString(PlaceOrderRequest("shop-1", List(21) { OrderItemRequest("shop-1-item-1", 1) })))
        assertEquals(HttpStatusCode.BadRequest, tooManyLines.status)
        assertEquals("INVALID_ITEM", Json.decodeFromString<ErrorResponse>(tooManyLines.bodyAsText()).code)

        for (badQty in listOf(0, 100)) {
            val qtyResp =
                postRaw(Json.encodeToString(PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", badQty)))))
            assertEquals(HttpStatusCode.BadRequest, qtyResp.status)
            assertEquals("INVALID_QUANTITY", Json.decodeFromString<ErrorResponse>(qtyResp.bodyAsText()).code)
        }

        val malformed = postRaw("{bad-json")
        assertEquals(HttpStatusCode.BadRequest, malformed.status)
        assertEquals("BAD_REQUEST", Json.decodeFromString<ErrorResponse>(malformed.bodyAsText()).code)
    }

    @Test
    fun buyerCannotReadOrCancelAnotherBuyersOrderAndCancelRespectsStateMachine() = testApplication {
        val clock = FakeClock(initialMillis = 3_000_000L)
        lateinit var container: AppContainer
        application { container = limenModule(testConfig, clock) }

        val buyer1Token = client.loginToken("buyer1@limen.demo")
        val buyer2Token = client.loginToken("buyer2@limen.demo")

        suspend fun place(token: String): OrderDto {
            val resp =
                client.post("/orders") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1)))))
                }
            assertEquals(HttpStatusCode.Created, resp.status)
            return Json.decodeFromString<OrderDto>(resp.bodyAsText())
        }

        val order1 = place(buyer1Token)

        // Buyer2 cannot see or cancel buyer1's order (404, never 403).
        val otherGet =
            client.get("/orders/${order1.id}") {
                header(HttpHeaders.Authorization, "Bearer $buyer2Token")
            }
        assertEquals(HttpStatusCode.NotFound, otherGet.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(otherGet.bodyAsText()).code)

        val otherCancel =
            client.post("/orders/${order1.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer $buyer2Token")
            }
        assertEquals(HttpStatusCode.NotFound, otherCancel.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(otherCancel.bodyAsText()).code)

        val otherList =
            client.get("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyer2Token")
            }
        assertEquals(emptyList(), Json.decodeFromString<List<OrderDto>>(otherList.bodyAsText()))

        // Buyer1 cancels CREATED order; repeating cancel is idempotent.
        val cancel1 =
            client.post("/orders/${order1.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.OK, cancel1.status)
        assertEquals(OrderStatus.CANCELLED, Json.decodeFromString<OrderDto>(cancel1.bodyAsText()).status)

        val cancelRepeat =
            client.post("/orders/${order1.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.OK, cancelRepeat.status)
        assertEquals(OrderStatus.CANCELLED, Json.decodeFromString<OrderDto>(cancelRepeat.bodyAsText()).status)

        // Buyer cannot cancel a PREPARING order -> 409 INVALID_TRANSITION.
        val order2 = place(buyer1Token)
        container.orderService.applyTransition(order2.id, TransitionActor.SELLER, OrderStatus.APPROVED, actorShopId = "shop-1")
        container.orderService.onPaymentVerified(order2.id)
        container.orderService.applyTransition(order2.id, TransitionActor.SELLER, OrderStatus.PREPARING, actorShopId = "shop-1")

        val blockedCancel =
            client.post("/orders/${order2.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(HttpStatusCode.Conflict, blockedCancel.status)
        assertEquals("INVALID_TRANSITION", Json.decodeFromString<ErrorResponse>(blockedCancel.bodyAsText()).code)

        // Lazy expiry reflected on GET /orders/{orderId}.
        val order3 = place(buyer1Token)
        clock.advanceBy(179_999L)
        val beforeExpiry =
            client.get("/orders/${order3.id}") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        assertEquals(OrderStatus.CREATED, Json.decodeFromString<OrderDto>(beforeExpiry.bodyAsText()).status)

        clock.advanceBy(1L)
        val afterExpiry =
            client.get("/orders/${order3.id}") {
                header(HttpHeaders.Authorization, "Bearer $buyer1Token")
            }
        val expiredDto = Json.decodeFromString<OrderDto>(afterExpiry.bodyAsText())
        assertEquals(OrderStatus.APPROVAL_TIMED_OUT, expiredDto.status)
        assertNull(expiredDto.approvalDeadlineMillis)
    }
}

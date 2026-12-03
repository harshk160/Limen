package io.github.harshk160.limen.server.shops

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.menu.MENU_MAX_ITEMS_PER_SHOP
import io.github.harshk160.limen.core.menu.MENU_MAX_PRICE_PAISE
import io.github.harshk160.limen.core.menu.MENU_NAME_MAX_LENGTH
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.limenModule
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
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

class ShopMenuRoutesTest {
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
    fun unauthenticatedAndBuyerRequestsToMenuRoutesAreRejected() = testApplication {
        application { limenModule(testConfig) }

        val validBody = Json.encodeToString(MenuItemInput("Test Samosa", Money(1_250L)))
        val unauthResponses =
            listOf(
                client.post("/shop/menu") {
                    contentType(ContentType.Application.Json)
                    setBody(validBody)
                },
                client.put("/shop/menu/shop-1-item-1") {
                    contentType(ContentType.Application.Json)
                    setBody(validBody)
                },
                client.delete("/shop/menu/shop-1-item-1"),
            )
        for (response in unauthResponses) {
            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals("UNAUTHORIZED", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val buyerResponses =
            listOf(
                client.post("/shop/menu") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                    contentType(ContentType.Application.Json)
                    setBody(validBody)
                },
                client.put("/shop/menu/shop-1-item-1") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                    contentType(ContentType.Application.Json)
                    setBody(validBody)
                },
                client.delete("/shop/menu/shop-1-item-1") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                },
            )
        for (response in buyerResponses) {
            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals("FORBIDDEN", Json.decodeFromString<ErrorResponse>(response.bodyAsText()).code)
        }
    }

    @Test
    fun ownerAddUpdateDeleteVisibleToBuyerAndNeverReusesIds() = testApplication {
        application { limenModule(testConfig) }

        val shop1Token = client.loginToken("shop1@limen.demo")
        val buyerToken = client.loginToken("buyer1@limen.demo")

        // Add item
        val addResp =
            client.post("/shop/menu") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("  Test Samosa  ", Money(1_250L), available = true)))
            }
        assertEquals(HttpStatusCode.Created, addResp.status)
        val created = Json.decodeFromString<MenuItemDto>(addResp.bodyAsText())
        assertEquals("shop-1-item-6", created.id)
        assertEquals("shop-1", created.shopId)
        assertEquals("Test Samosa", created.name)
        assertEquals(Money(1_250L), created.price)
        assertNull(created.imageUrl)
        assertTrue(created.available)

        // Buyer immediately sees the added item
        val buyerMenuAfterAdd =
            Json.decodeFromString<List<MenuItemDto>>(
                client.get("/shops/shop-1/menu") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(created, buyerMenuAfterAdd.firstOrNull { it.id == created.id })

        // Update item name, price, and availability
        val updateResp =
            client.put("/shop/menu/${created.id}") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Paneer Samosa", Money(2_000L), available = false)))
            }
        assertEquals(HttpStatusCode.OK, updateResp.status)
        val updated = Json.decodeFromString<MenuItemDto>(updateResp.bodyAsText())
        assertEquals(created.id, updated.id)
        assertEquals("Paneer Samosa", updated.name)
        assertEquals(Money(2_000L), updated.price)
        assertFalse(updated.available)

        // Buyer sees updated fields
        val buyerMenuAfterUpdate =
            Json.decodeFromString<List<MenuItemDto>>(
                client.get("/shops/shop-1/menu") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals(updated, buyerMenuAfterUpdate.firstOrNull { it.id == created.id })

        // Delete -> 204 with empty body, item disappears from menu
        val deleteResp =
            client.delete("/shop/menu/${created.id}") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.NoContent, deleteResp.status)
        assertEquals("", deleteResp.bodyAsText())

        val buyerMenuAfterDelete =
            Json.decodeFromString<List<MenuItemDto>>(
                client.get("/shops/shop-1/menu") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertNull(buyerMenuAfterDelete.firstOrNull { it.id == created.id })

        // Adding again must NOT reuse shop-1-item-6
        val addAgainResp =
            client.post("/shop/menu") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Paneer Samosa", Money(2_000L), available = true)))
            }
        assertEquals(HttpStatusCode.Created, addAgainResp.status)
        val recreated = Json.decodeFromString<MenuItemDto>(addAgainResp.bodyAsText())
        assertEquals("shop-1-item-7", recreated.id)
    }

    @Test
    fun validationErrorsBoundaryValuesAndMalformedJsonAreHandled() = testApplication {
        application { limenModule(testConfig) }

        val shop1Token = client.loginToken("shop1@limen.demo")

        val invalidCases =
            listOf(
                MenuItemInput("   ", Money(1_000L)) to "Item name is required.",
                MenuItemInput("a".repeat(MENU_NAME_MAX_LENGTH + 1), Money(1_000L)) to
                    "Item name must be at most 60 characters.",
                MenuItemInput("Bad\tName", Money(1_000L)) to "Item name contains invalid characters.",
                MenuItemInput("Zero Price", Money(0L)) to "Price must be between \u20B90.01 and \u20B91000.00.",
                MenuItemInput("Too Pricey", Money(MENU_MAX_PRICE_PAISE + 1L)) to
                    "Price must be between \u20B90.01 and \u20B91000.00.",
            )

        for ((input, expectedMessage) in invalidCases) {
            val resp =
                client.post("/shop/menu") {
                    header(HttpHeaders.Authorization, "Bearer $shop1Token")
                    contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(input))
                }
            assertEquals(HttpStatusCode.BadRequest, resp.status, "Expected 400 for: $input")
            val err = Json.decodeFromString<ErrorResponse>(resp.bodyAsText())
            assertEquals("INVALID_MENU_ITEM", err.code)
            assertEquals(expectedMessage, err.message)
        }

        // Boundary values: exactly 60 chars and price 100_000 paise succeed.
        val maxBoundaryResp =
            client.post("/shop/menu") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        MenuItemInput("x".repeat(MENU_NAME_MAX_LENGTH), Money(MENU_MAX_PRICE_PAISE)),
                    ),
                )
            }
        assertEquals(HttpStatusCode.Created, maxBoundaryResp.status)
        val boundaryItem = Json.decodeFromString<MenuItemDto>(maxBoundaryResp.bodyAsText())
        assertEquals(MENU_NAME_MAX_LENGTH, boundaryItem.name.length)
        assertEquals(Money(MENU_MAX_PRICE_PAISE), boundaryItem.price)

        // Malformed JSON -> 400 BAD_REQUEST on POST and PUT
        val badPost =
            client.post("/shop/menu") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody("{malformed")
            }
        assertEquals(HttpStatusCode.BadRequest, badPost.status)
        assertEquals("BAD_REQUEST", Json.decodeFromString<ErrorResponse>(badPost.bodyAsText()).code)

        val badPut =
            client.put("/shop/menu/shop-1-item-1") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody("{malformed")
            }
        assertEquals(HttpStatusCode.BadRequest, badPut.status)
        assertEquals("BAD_REQUEST", Json.decodeFromString<ErrorResponse>(badPut.bodyAsText()).code)
    }

    @Test
    fun duplicateNamesAndCrossShopOrUnknownItemMutationsAreRejected() = testApplication {
        application { limenModule(testConfig) }

        val shop1Token = client.loginToken("shop1@limen.demo")
        val shop2Token = client.loginToken("shop2@limen.demo")

        // Duplicate name (different case and extra spaces) -> 409 DUPLICATE_ITEM_NAME
        val dupAdd =
            client.post("/shop/menu") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("  veg SANDWICH  ", Money(6_500L))))
            }
        assertEquals(HttpStatusCode.Conflict, dupAdd.status)
        val dupAddErr = Json.decodeFromString<ErrorResponse>(dupAdd.bodyAsText())
        assertEquals("DUPLICATE_ITEM_NAME", dupAddErr.code)
        assertEquals("This shop already has an item with that name.", dupAddErr.message)

        // Update to another item's name -> 409 DUPLICATE_ITEM_NAME
        val dupUpdate =
            client.put("/shop/menu/shop-1-item-1") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("  MASALA dosa ", Money(6_500L))))
            }
        assertEquals(HttpStatusCode.Conflict, dupUpdate.status)
        assertEquals("DUPLICATE_ITEM_NAME", Json.decodeFromString<ErrorResponse>(dupUpdate.bodyAsText()).code)

        // Update keeping its own name works
        val sameNameUpdate =
            client.put("/shop/menu/shop-1-item-1") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Veg Sandwich", Money(6_500L), available = true)))
            }
        assertEquals(HttpStatusCode.OK, sameNameUpdate.status)
        assertEquals(Money(6_500L), Json.decodeFromString<MenuItemDto>(sameNameUpdate.bodyAsText()).price)

        // Unknown item -> 404 NOT_FOUND on PUT and DELETE
        val unknownPut =
            client.put("/shop/menu/shop-1-item-999") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Ghost", Money(1_000L))))
            }
        assertEquals(HttpStatusCode.NotFound, unknownPut.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(unknownPut.bodyAsText()).code)

        val unknownDelete =
            client.delete("/shop/menu/shop-1-item-999") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.NotFound, unknownDelete.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(unknownDelete.bodyAsText()).code)

        // Shop2 seller trying to update or delete shop-1's item -> 404 and shop-1 menu unchanged
        val crossPut =
            client.put("/shop/menu/shop-1-item-1") {
                header(HttpHeaders.Authorization, "Bearer $shop2Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Tampered", Money(1_000L))))
            }
        assertEquals(HttpStatusCode.NotFound, crossPut.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(crossPut.bodyAsText()).code)

        val crossDelete =
            client.delete("/shop/menu/shop-1-item-1") {
                header(HttpHeaders.Authorization, "Bearer $shop2Token")
            }
        assertEquals(HttpStatusCode.NotFound, crossDelete.status)
        assertEquals("NOT_FOUND", Json.decodeFromString<ErrorResponse>(crossDelete.bodyAsText()).code)

        val shop1Menu =
            Json.decodeFromString<List<MenuItemDto>>(
                client.get("/shops/shop-1/menu") {
                    header(HttpHeaders.Authorization, "Bearer $shop1Token")
                }.bodyAsText(),
            )
        val item1 = assertNotNull(shop1Menu.firstOrNull { it.id == "shop-1-item-1" })
        assertEquals("Veg Sandwich", item1.name)
        assertEquals(Money(6_500L), item1.price)
    }

    @Test
    fun addingFiftyFirstItemReturnsMenuLimitReached() = testApplication {
        application { limenModule(testConfig) }

        val shop1Token = client.loginToken("shop1@limen.demo")
        // 5 seeded + 45 added = 50
        for (i in 1..(MENU_MAX_ITEMS_PER_SHOP - 5)) {
            val resp =
                client.post("/shop/menu") {
                    header(HttpHeaders.Authorization, "Bearer $shop1Token")
                    contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(MenuItemInput("Extra Item $i", Money(1_000L))))
                }
            assertEquals(HttpStatusCode.Created, resp.status, "Expected 201 on item #$i")
        }

        val fiftyFirstResp =
            client.post("/shop/menu") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Item 51", Money(1_000L))))
            }
        assertEquals(HttpStatusCode.Conflict, fiftyFirstResp.status)
        val err = Json.decodeFromString<ErrorResponse>(fiftyFirstResp.bodyAsText())
        assertEquals("MENU_LIMIT_REACHED", err.code)
        assertEquals("A shop can have at most 50 menu items.", err.message)
    }

    @Test
    fun existingOrdersKeepPriceSnapshotsWhileDeletedOrUnavailableItemsAreRejectedForNewOrders() = testApplication {
        application { limenModule(testConfig) }

        val shop1Token = client.loginToken("shop1@limen.demo")
        val buyerToken = client.loginToken("buyer1@limen.demo")

        // Place order for Veg Sandwich at seeded price ₹60.00 (6000 paise)
        val orderResp =
            client.post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 2))),
                    ),
                )
            }
        assertEquals(HttpStatusCode.Created, orderResp.status)
        val placedOrder = Json.decodeFromString<OrderDto>(orderResp.bodyAsText())
        assertEquals(Money(6_000L), placedOrder.lines.single().unitPrice)
        assertEquals(Money(12_000L), placedOrder.amounts.subtotal)
        assertEquals(Money(12_600L), placedOrder.amounts.customerPays)

        // Seller changes price to ₹90.00 and renames item
        val priceChangeResp =
            client.put("/shop/menu/shop-1-item-1") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Deluxe Veg Sandwich", Money(9_000L), available = true)))
            }
        assertEquals(HttpStatusCode.OK, priceChangeResp.status)

        // Existing order keeps its original snapshot name, unitPrice, subtotal, and totals
        val fetchedOrder =
            Json.decodeFromString<OrderDto>(
                client.get("/orders/${placedOrder.id}") {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }.bodyAsText(),
            )
        assertEquals("Veg Sandwich", fetchedOrder.lines.single().name)
        assertEquals(Money(6_000L), fetchedOrder.lines.single().unitPrice)
        assertEquals(Money(12_000L), fetchedOrder.amounts.subtotal)
        assertEquals(Money(600L), fetchedOrder.amounts.platformCommission)
        assertEquals(Money(12_600L), fetchedOrder.amounts.customerPays)
        assertEquals(Money(12_000L), fetchedOrder.amounts.shopPayable)

        // Seller marks shop-1-item-2 unavailable -> placing order returns 400 INVALID_ITEM
        val makeUnavailableResp =
            client.put("/shop/menu/shop-1-item-2") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(MenuItemInput("Masala Dosa", Money(8_000L), available = false)))
            }
        assertEquals(HttpStatusCode.OK, makeUnavailableResp.status)

        val unavailableOrderResp =
            client.post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-2", 1))),
                    ),
                )
            }
        assertEquals(HttpStatusCode.BadRequest, unavailableOrderResp.status)
        assertEquals("INVALID_ITEM", Json.decodeFromString<ErrorResponse>(unavailableOrderResp.bodyAsText()).code)

        // Seller deletes shop-1-item-3 -> placing order returns 400 INVALID_ITEM
        val deleteResp =
            client.delete("/shop/menu/shop-1-item-3") {
                header(HttpHeaders.Authorization, "Bearer $shop1Token")
            }
        assertEquals(HttpStatusCode.NoContent, deleteResp.status)

        val deletedOrderResp =
            client.post("/orders") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(
                    Json.encodeToString(
                        PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-3", 1))),
                    ),
                )
            }
        assertEquals(HttpStatusCode.BadRequest, deletedOrderResp.status)
        assertEquals("INVALID_ITEM", Json.decodeFromString<ErrorResponse>(deletedOrderResp.bodyAsText()).code)
    }
}

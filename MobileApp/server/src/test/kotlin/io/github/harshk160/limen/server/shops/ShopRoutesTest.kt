package io.github.harshk160.limen.server.shops

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.dto.UpdateShopStatusRequest
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.limenModule
import io.ktor.client.HttpClient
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

class ShopRoutesTest {
    private val testConfig =
        ServerConfig(
            jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
            passwordIterations = 1_000,
            demoPassword = "test-demo-password",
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
    fun unauthenticatedRequestsToEveryShopEndpointReturnUnauthorized() = testApplication {
        application { limenModule(testConfig) }

        val responses =
            listOf(
                client.get("/shops"),
                client.get("/shops/shop-1"),
                client.get("/shops/shop-1/menu"),
                client.get("/me/shop"),
                client.put("/shops/shop-1/status") {
                    contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(UpdateShopStatusRequest(ShopStatus.PAUSED)))
                },
            )

        for (response in responses) {
            assertEquals(HttpStatusCode.Unauthorized, response.status)
            val error = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
            assertEquals("UNAUTHORIZED", error.code)
        }
    }

    @Test
    fun listShopsAsBuyerAndSellerReturnsThreeSeededShopsWithoutOwnerId() = testApplication {
        application { limenModule(testConfig) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val sellerToken = client.loginToken("shop1@limen.demo")

        for (token in listOf(buyerToken, sellerToken)) {
            val response =
                client.get("/shops") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
            assertEquals(HttpStatusCode.OK, response.status)
            val rawBody = response.bodyAsText()
            assertFalse(rawBody.contains("owner"))
            assertFalse(rawBody.contains("u-seller-"))

            val shops = Json.decodeFromString<List<ShopDto>>(rawBody)
            assertEquals(
                listOf(
                    Triple("shop-1", "Campus Canteen", ShopStatus.ACCEPTING),
                    Triple("shop-2", "Chai Point", ShopStatus.RUSH),
                    Triple("shop-3", "Roll Express", ShopStatus.PAUSED),
                ),
                shops.map { Triple(it.id, it.name, it.status) },
            )
        }
    }

    @Test
    fun getShopAndMenuReturnExpectedItemsAndUnknownShopReturnsNotFound() = testApplication {
        application { limenModule(testConfig) }

        val buyerToken = client.loginToken("buyer1@limen.demo")

        val shopResponse =
            client.get("/shops/shop-1") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.OK, shopResponse.status)
        val shopRaw = shopResponse.bodyAsText()
        assertFalse(shopRaw.contains("owner"))
        assertFalse(shopRaw.contains("u-seller-1"))
        val shop = Json.decodeFromString<ShopDto>(shopRaw)
        assertEquals("shop-1", shop.id)
        assertEquals("Campus Canteen", shop.name)

        val menuResponse =
            client.get("/shops/shop-1/menu") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.OK, menuResponse.status)
        val menu = Json.decodeFromString<List<MenuItemDto>>(menuResponse.bodyAsText())
        assertEquals(
            listOf(
                Triple("shop-1-item-1", "Veg Sandwich", Money(6_000L)),
                Triple("shop-1-item-2", "Masala Dosa", Money(8_000L)),
                Triple("shop-1-item-3", "Samosa (2 pcs)", Money(3_000L)),
                Triple("shop-1-item-4", "Cold Coffee", Money(5_000L)),
                Triple("shop-1-item-5", "Fresh Lime Soda", Money(3_500L)),
            ),
            menu.map { Triple(it.id, it.name, it.price) },
        )

        for (path in listOf("/shops/shop-unknown", "/shops/shop-unknown/menu")) {
            val missing =
                client.get(path) {
                    header(HttpHeaders.Authorization, "Bearer $buyerToken")
                }
            assertEquals(HttpStatusCode.NotFound, missing.status)
            val error = Json.decodeFromString<ErrorResponse>(missing.bodyAsText())
            assertEquals("NOT_FOUND", error.code)
            assertEquals("Shop not found", error.message)
        }
    }

    @Test
    fun meShopReturnsOwnedShopForSellerAndForbiddenForBuyer() = testApplication {
        application { limenModule(testConfig) }

        val sellerToken = client.loginToken("shop1@limen.demo")
        val sellerResponse =
            client.get("/me/shop") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
            }
        assertEquals(HttpStatusCode.OK, sellerResponse.status)
        val rawBody = sellerResponse.bodyAsText()
        assertFalse(rawBody.contains("owner"))
        assertFalse(rawBody.contains("u-seller-1"))
        val shop = Json.decodeFromString<ShopDto>(rawBody)
        assertEquals("shop-1", shop.id)
        assertEquals("Campus Canteen", shop.name)

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val buyerResponse =
            client.get("/me/shop") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }
        assertEquals(HttpStatusCode.Forbidden, buyerResponse.status)
        val error = Json.decodeFromString<ErrorResponse>(buyerResponse.bodyAsText())
        assertEquals("FORBIDDEN", error.code)
    }

    @Test
    fun statusUpdateSucceedsForOwnerAndReflectsInSubsequentGet() = testApplication {
        application { limenModule(testConfig) }

        val sellerToken = client.loginToken("shop1@limen.demo")
        val putResponse =
            client.put("/shops/shop-1/status") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(UpdateShopStatusRequest(ShopStatus.PAUSED)))
            }
        assertEquals(HttpStatusCode.OK, putResponse.status)
        val updated = Json.decodeFromString<ShopDto>(putResponse.bodyAsText())
        assertEquals(ShopStatus.PAUSED, updated.status)

        val getResponse =
            client.get("/shops/shop-1") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
            }
        assertEquals(HttpStatusCode.OK, getResponse.status)
        val fetched = Json.decodeFromString<ShopDto>(getResponse.bodyAsText())
        assertEquals(ShopStatus.PAUSED, fetched.status)
    }

    @Test
    fun statusUpdateRejectsNonOwnerSellerBuyerUnknownShopAndInvalidBody() = testApplication {
        application { limenModule(testConfig) }

        val otherSellerToken = client.loginToken("shop2@limen.demo")
        val nonOwnerResponse =
            client.put("/shops/shop-1/status") {
                header(HttpHeaders.Authorization, "Bearer $otherSellerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(UpdateShopStatusRequest(ShopStatus.PAUSED)))
            }
        assertEquals(HttpStatusCode.Forbidden, nonOwnerResponse.status)
        val nonOwnerError = Json.decodeFromString<ErrorResponse>(nonOwnerResponse.bodyAsText())
        assertEquals("FORBIDDEN", nonOwnerError.code)
        assertEquals("Not your shop", nonOwnerError.message)

        // Confirm shop-1 status was not modified.
        val checkUnchanged =
            client.get("/shops/shop-1") {
                header(HttpHeaders.Authorization, "Bearer $otherSellerToken")
            }
        assertEquals(ShopStatus.ACCEPTING, Json.decodeFromString<ShopDto>(checkUnchanged.bodyAsText()).status)

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val buyerResponse =
            client.put("/shops/shop-1/status") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(UpdateShopStatusRequest(ShopStatus.PAUSED)))
            }
        assertEquals(HttpStatusCode.Forbidden, buyerResponse.status)
        assertEquals("FORBIDDEN", Json.decodeFromString<ErrorResponse>(buyerResponse.bodyAsText()).code)

        val ownerToken = client.loginToken("shop1@limen.demo")
        val unknownShopResponse =
            client.put("/shops/shop-unknown/status") {
                header(HttpHeaders.Authorization, "Bearer $ownerToken")
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(UpdateShopStatusRequest(ShopStatus.RUSH)))
            }
        assertEquals(HttpStatusCode.NotFound, unknownShopResponse.status)
        val unknownError = Json.decodeFromString<ErrorResponse>(unknownShopResponse.bodyAsText())
        assertEquals("NOT_FOUND", unknownError.code)
        assertEquals("Shop not found", unknownError.message)

        for (invalidPayload in listOf("""{"status":"INVALID"}""", "{}", "{malformed")) {
            val badBodyResponse =
                client.put("/shops/shop-1/status") {
                    header(HttpHeaders.Authorization, "Bearer $ownerToken")
                    contentType(ContentType.Application.Json)
                    setBody(invalidPayload)
                }
            assertEquals(HttpStatusCode.BadRequest, badBodyResponse.status, "Expected 400 for: $invalidPayload")
            val badError = Json.decodeFromString<ErrorResponse>(badBodyResponse.bodyAsText())
            assertEquals("BAD_REQUEST", badError.code)
        }
    }
}

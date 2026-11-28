package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.UserRole
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class AuthDtoTest {
    @Test
    fun loginRequestResponseAndMeRoundTripThroughJson() {
        val req = LoginRequest(email = "buyer1@limen.demo", password = "secret-password")
        val reqJson = Json.encodeToString(req)
        assertEquals(req, Json.decodeFromString<LoginRequest>(reqJson))
        assertFalse(req.toString().contains("buyer1@limen.demo"))
        assertFalse(req.toString().contains("secret-password"))

        val res =
            LoginResponse(
                token = "jwt-token-value",
                userId = "u-buyer-1",
                displayName = "Buyer One",
                roles = setOf(UserRole.BUYER),
            )
        val resJson = Json.encodeToString(res)
        assertEquals(res, Json.decodeFromString<LoginResponse>(resJson))
        assertFalse(res.toString().contains("jwt-token-value"))

        val me =
            MeResponse(
                userId = "u-seller-1",
                email = "shop1@limen.demo",
                displayName = "Campus Chai & Snacks",
                roles = setOf(UserRole.SELLER),
            )
        val meJson = Json.encodeToString(me)
        assertEquals(me, Json.decodeFromString<MeResponse>(meJson))
    }
}

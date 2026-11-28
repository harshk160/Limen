package io.github.harshk160.limen.server.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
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
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.util.Date
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoleGuardTest {
    private val testConfig =
        ServerConfig(
            jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
            passwordIterations = 1_000,
            demoPassword = "test-demo-password",
        )

    private fun Application.installTestProtectedRoutes(
        onSellerInvoked: () -> Unit = {},
        onBuyerInvoked: () -> Unit = {},
    ) {
        limenModule(testConfig)
        routing {
            authenticate(JWT_AUTH_NAME) {
                requireRole(UserRole.SELLER) {
                    get("/test/seller-only") {
                        onSellerInvoked()
                        call.respondText("seller-ok")
                    }
                }
                requireRole(UserRole.BUYER) {
                    get("/test/buyer-only") {
                        onBuyerInvoked()
                        call.respondText("buyer-ok")
                    }
                }
            }
        }
    }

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
    fun buyerOnSellerOnlyRouteReturnsForbiddenAndSkipsHandler() = testApplication {
        var handlerInvoked = false
        application { installTestProtectedRoutes(onSellerInvoked = { handlerInvoked = true }) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val response =
            client.get("/test/seller-only") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertFalse(handlerInvoked)
        val error = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("FORBIDDEN", error.code)
    }

    @Test
    fun sellerOnSellerOnlyRouteReturnsOk() = testApplication {
        var handlerInvoked = false
        application { installTestProtectedRoutes(onSellerInvoked = { handlerInvoked = true }) }

        val sellerToken = client.loginToken("shop1@limen.demo")
        val response =
            client.get("/test/seller-only") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
            }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("seller-ok", response.bodyAsText())
        assertTrue(handlerInvoked)
    }

    @Test
    fun sellerOnBuyerOnlyRouteReturnsForbiddenAndSkipsHandler() = testApplication {
        var handlerInvoked = false
        application { installTestProtectedRoutes(onBuyerInvoked = { handlerInvoked = true }) }

        val sellerToken = client.loginToken("shop1@limen.demo")
        val response =
            client.get("/test/buyer-only") {
                header(HttpHeaders.Authorization, "Bearer $sellerToken")
            }

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertFalse(handlerInvoked)
        val error = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("FORBIDDEN", error.code)
    }

    @Test
    fun buyerOnBuyerOnlyRouteReturnsOk() = testApplication {
        var handlerInvoked = false
        application { installTestProtectedRoutes(onBuyerInvoked = { handlerInvoked = true }) }

        val buyerToken = client.loginToken("buyer1@limen.demo")
        val response =
            client.get("/test/buyer-only") {
                header(HttpHeaders.Authorization, "Bearer $buyerToken")
            }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("buyer-ok", response.bodyAsText())
        assertTrue(handlerInvoked)
    }

    @Test
    fun unauthenticatedRequestToRoleGuardedRouteReturnsUnauthorized() = testApplication {
        var handlerInvoked = false
        application { installTestProtectedRoutes(onSellerInvoked = { handlerInvoked = true }) }

        val response = client.get("/test/seller-only")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertFalse(handlerInvoked)
        val error = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("UNAUTHORIZED", error.code)
    }

    @Test
    fun forgedSellerRoleClaimForBuyerAccountStillReturnsForbidden() = testApplication {
        var handlerInvoked = false
        application { installTestProtectedRoutes(onSellerInvoked = { handlerInvoked = true }) }

        val forgedToken =
            JWT
                .create()
                .withIssuer(testConfig.jwtIssuer)
                .withAudience(testConfig.jwtAudience)
                .withSubject("u-buyer-1")
                .withClaim("roles", listOf("SELLER"))
                .withIssuedAt(Date())
                .withExpiresAt(Date(System.currentTimeMillis() + 60_000L))
                .withJWTId(UUID.randomUUID().toString())
                .sign(Algorithm.HMAC256(testConfig.jwtSecret))

        val response =
            client.get("/test/seller-only") {
                header(HttpHeaders.Authorization, "Bearer $forgedToken")
            }

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertFalse(handlerInvoked)
        val error = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("FORBIDDEN", error.code)
    }
}

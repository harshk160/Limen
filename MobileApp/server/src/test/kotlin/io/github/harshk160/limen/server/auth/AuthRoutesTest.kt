package io.github.harshk160.limen.server.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MeResponse
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.limenModule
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
import java.util.Date
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AuthRoutesTest {
    private val testConfig =
        ServerConfig(
            jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
            passwordIterations = 1_000,
            demoPassword = "test-demo-password",
        )

    @Test
    fun loginSuccessReturnsJwtClaimsAndNoStoreHeader() = testApplication {
        application { limenModule(testConfig) }

        val response =
            client.post("/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(LoginRequest("buyer1@limen.demo", testConfig.demoPassword)))
            }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])

        val login = Json.decodeFromString<LoginResponse>(response.bodyAsText())
        assertEquals("u-buyer-1", login.userId)
        assertEquals("Buyer One", login.displayName)
        assertEquals(setOf(UserRole.BUYER), login.roles)

        val decoded = JWT.require(Algorithm.HMAC256(testConfig.jwtSecret)).build().verify(login.token)
        assertEquals(testConfig.jwtIssuer, decoded.issuer)
        assertTrue(decoded.audience.contains(testConfig.jwtAudience))
        assertEquals("u-buyer-1", decoded.subject)
        assertEquals(listOf("BUYER"), decoded.getClaim("roles").asList(String::class.java))
        assertNotNull(decoded.issuedAt)
        assertNotNull(decoded.expiresAt)
        assertNotNull(decoded.id)
    }

    @Test
    fun wrongPasswordAndUnknownEmailReturnIdenticalUnauthorizedError() = testApplication {
        application { limenModule(testConfig) }

        val wrongPasswordResponse =
            client.post("/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(LoginRequest("buyer1@limen.demo", "wrong-password")))
            }

        val unknownEmailResponse =
            client.post("/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(LoginRequest("missing@limen.demo", testConfig.demoPassword)))
            }

        assertEquals(HttpStatusCode.Unauthorized, wrongPasswordResponse.status)
        assertEquals(HttpStatusCode.Unauthorized, unknownEmailResponse.status)

        val wrongBody = wrongPasswordResponse.bodyAsText()
        val unknownBody = unknownEmailResponse.bodyAsText()
        assertEquals(wrongBody, unknownBody)

        val error = Json.decodeFromString<ErrorResponse>(wrongBody)
        assertEquals("INVALID_CREDENTIALS", error.code)
        assertEquals("Invalid email or password", error.message)
    }

    @Test
    fun blankOversizedAndMalformedLoginInputsReturnBadRequest() = testApplication {
        application { limenModule(testConfig) }

        val invalidBodies =
            listOf(
                Json.encodeToString(LoginRequest("   ", testConfig.demoPassword)),
                Json.encodeToString(LoginRequest("a".repeat(255) + "@x.io", testConfig.demoPassword)),
                Json.encodeToString(LoginRequest("buyer1@limen.demo", "")),
                Json.encodeToString(LoginRequest("buyer1@limen.demo", "p".repeat(129))),
                "{not valid json",
            )

        for (payload in invalidBodies) {
            val response =
                client.post("/auth/login") {
                    contentType(ContentType.Application.Json)
                    setBody(payload)
                }
            assertEquals(HttpStatusCode.BadRequest, response.status, "Expected 400 for payload: $payload")
            val err = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
            assertEquals("BAD_REQUEST", err.code)
        }
    }

    @Test
    fun meWithValidTokenReturnsUserWithStoreAuthoritativeRoles() = testApplication {
        application { limenModule(testConfig) }

        val loginResponse =
            client.post("/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(LoginRequest("shop1@limen.demo", testConfig.demoPassword)))
            }
        val token = Json.decodeFromString<LoginResponse>(loginResponse.bodyAsText()).token

        val meResponse =
            client.get("/auth/me") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }

        assertEquals(HttpStatusCode.OK, meResponse.status)
        val me = Json.decodeFromString<MeResponse>(meResponse.bodyAsText())
        assertEquals("u-seller-1", me.userId)
        assertEquals("shop1@limen.demo", me.email)
        assertEquals(setOf(UserRole.SELLER), me.roles)

        // Forged role claim in a signed token must never override roles stored in UserService.
        val forgedRoleToken =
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

        val buyerMeResponse =
            client.get("/auth/me") {
                header(HttpHeaders.Authorization, "Bearer $forgedRoleToken")
            }
        assertEquals(HttpStatusCode.OK, buyerMeResponse.status)
        val buyerMe = Json.decodeFromString<MeResponse>(buyerMeResponse.bodyAsText())
        assertEquals(setOf(UserRole.BUYER), buyerMe.roles)
    }

    @Test
    fun meWithoutTokenReturnsUnauthorized() = testApplication {
        application { limenModule(testConfig) }

        val response = client.get("/auth/me")
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        val err = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("UNAUTHORIZED", err.code)
    }

    @Test
    fun meWithTamperedTokenReturnsUnauthorized() = testApplication {
        application { limenModule(testConfig) }

        val loginResponse =
            client.post("/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(Json.encodeToString(LoginRequest("buyer1@limen.demo", testConfig.demoPassword)))
            }
        val token = Json.decodeFromString<LoginResponse>(loginResponse.bodyAsText()).token
        val sigStart = token.lastIndexOf('.') + 1
        val flippedFirstSigChar = if (token[sigStart] == 'A') 'B' else 'A'
        val tampered = token.substring(0, sigStart) + flippedFirstSigChar + token.substring(sigStart + 1)

        val response =
            client.get("/auth/me") {
                header(HttpHeaders.Authorization, "Bearer $tampered")
            }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        val err = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("UNAUTHORIZED", err.code)
    }

    @Test
    fun meWithExpiredTokenReturnsUnauthorized() = testApplication {
        application { limenModule(testConfig) }

        val expiredToken =
            JWT
                .create()
                .withIssuer(testConfig.jwtIssuer)
                .withAudience(testConfig.jwtAudience)
                .withSubject("u-buyer-1")
                .withClaim("roles", listOf("BUYER"))
                .withIssuedAt(Date(System.currentTimeMillis() - 120_000L))
                .withExpiresAt(Date(System.currentTimeMillis() - 60_000L))
                .withJWTId(UUID.randomUUID().toString())
                .sign(Algorithm.HMAC256(testConfig.jwtSecret))

        val response =
            client.get("/auth/me") {
                header(HttpHeaders.Authorization, "Bearer $expiredToken")
            }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        val err = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("UNAUTHORIZED", err.code)
    }

    @Test
    fun meWithWrongIssuerOrAudienceReturnsUnauthorized() = testApplication {
        application { limenModule(testConfig) }

        val wrongIssuerToken =
            JWT
                .create()
                .withIssuer("other-issuer")
                .withAudience(testConfig.jwtAudience)
                .withSubject("u-buyer-1")
                .withIssuedAt(Date())
                .withExpiresAt(Date(System.currentTimeMillis() + 60_000L))
                .withJWTId(UUID.randomUUID().toString())
                .sign(Algorithm.HMAC256(testConfig.jwtSecret))

        val wrongAudienceToken =
            JWT
                .create()
                .withIssuer(testConfig.jwtIssuer)
                .withAudience("other-audience")
                .withSubject("u-buyer-1")
                .withIssuedAt(Date())
                .withExpiresAt(Date(System.currentTimeMillis() + 60_000L))
                .withJWTId(UUID.randomUUID().toString())
                .sign(Algorithm.HMAC256(testConfig.jwtSecret))

        for (badToken in listOf(wrongIssuerToken, wrongAudienceToken)) {
            val response =
                client.get("/auth/me") {
                    header(HttpHeaders.Authorization, "Bearer $badToken")
                }
            assertEquals(HttpStatusCode.Unauthorized, response.status)
            val err = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
            assertEquals("UNAUTHORIZED", err.code)
        }
    }

    @Test
    fun meWithUnknownUserSubjectReturnsUnauthorized() = testApplication {
        application { limenModule(testConfig) }

        val deletedUserToken =
            JWT
                .create()
                .withIssuer(testConfig.jwtIssuer)
                .withAudience(testConfig.jwtAudience)
                .withSubject("u-deleted-user")
                .withClaim("roles", listOf("BUYER"))
                .withIssuedAt(Date())
                .withExpiresAt(Date(System.currentTimeMillis() + 60_000L))
                .withJWTId(UUID.randomUUID().toString())
                .sign(Algorithm.HMAC256(testConfig.jwtSecret))

        val response =
            client.get("/auth/me") {
                header(HttpHeaders.Authorization, "Bearer $deletedUserToken")
            }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        val err = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("UNAUTHORIZED", err.code)
    }
}

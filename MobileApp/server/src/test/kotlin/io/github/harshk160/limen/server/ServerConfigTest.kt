package io.github.harshk160.limen.server

import io.github.harshk160.limen.core.domain.TimeoutPolicy
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ServerConfigTest {
    @Test
    fun fromEnvUsesExpectedDefaultsAndGeneratesEphemeralSecret() {
        val configA = ServerConfig.fromEnv(emptyMap())
        val configB = ServerConfig.fromEnv(emptyMap())

        assertEquals(8080, configA.port)
        assertEquals("limen", configA.jwtIssuer)
        assertEquals("limen-clients", configA.jwtAudience)
        assertEquals(720L * 60_000L, configA.tokenTtlMillis)
        assertEquals(600_000, configA.passwordIterations)
        assertEquals("limen-demo-1234", configA.demoPassword)
        assertEquals(TimeoutPolicy(180_000L, 300_000L), configA.timeoutPolicy)
        assertTrue(configA.jwtSecret.length >= ServerConfig.MIN_JWT_SECRET_LENGTH)
        assertNotEquals(configA.jwtSecret, configB.jwtSecret)
    }

    @Test
    fun fromEnvReadsAllOverrides() {
        val customSecret = "custom-test-signing-key-at-least-32-chars"
        val config =
            ServerConfig.fromEnv(
                mapOf(
                    "PORT" to "9090",
                    "LIMEN_JWT_SECRET" to customSecret,
                    "LIMEN_TOKEN_TTL_MINUTES" to "30",
                    "LIMEN_PBKDF2_ITERATIONS" to "10000",
                    "LIMEN_DEMO_PASSWORD" to "custom-demo-pass",
                    "LIMEN_APPROVAL_WINDOW_SECONDS" to "45",
                    "LIMEN_PAYMENT_WINDOW_SECONDS" to "90",
                ),
            )

        assertEquals(9090, config.port)
        assertEquals(customSecret, config.jwtSecret)
        assertEquals(30L * 60_000L, config.tokenTtlMillis)
        assertEquals(10_000, config.passwordIterations)
        assertEquals("custom-demo-pass", config.demoPassword)
        assertEquals(TimeoutPolicy(45_000L, 90_000L), config.timeoutPolicy)
    }

    @Test
    fun rejectsJwtSecretShorterThan32Characters() {
        val shortDirect =
            assertFailsWith<IllegalArgumentException> {
                ServerConfig(
                    jwtSecret = "a".repeat(31),
                    passwordIterations = 1_000,
                )
            }
        assertTrue(shortDirect.message.orEmpty().contains("32"))

        val shortFromEnv =
            assertFailsWith<IllegalArgumentException> {
                ServerConfig.fromEnv(mapOf("LIMEN_JWT_SECRET" to "too-short-secret"))
            }
        assertTrue(shortFromEnv.message.orEmpty().contains("32"))
    }

    @Test
    fun toStringRedactsSecrets() {
        val secretValue = "super-secret-value-at-least-32-chars-123"
        val config =
            ServerConfig(
                jwtSecret = secretValue,
                passwordIterations = 1_000,
                demoPassword = "secret-demo-password",
            )

        val rendered = config.toString()
        assertFalse(rendered.contains(secretValue))
        assertFalse(rendered.contains("secret-demo-password"))
    }

    @Test
    fun limenModuleAcceptsCustomConfigWithLowIterations() = testApplication {
        val testConfig =
            ServerConfig(
                jwtSecret = "test-signing-key-for-unit-tests-32-chars",
                passwordIterations = 1_000,
            )

        application {
            limenModule(testConfig)
        }

        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
    }
}

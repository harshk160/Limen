package io.github.harshk160.limen.server

import io.github.harshk160.limen.core.domain.TimeoutPolicy
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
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
        assertTrue(configA.jwtSecret.isNotBlank())
        assertNotEquals(configA.jwtSecret, configB.jwtSecret)
    }

    @Test
    fun fromEnvReadsAllOverrides() {
        val config =
            ServerConfig.fromEnv(
                mapOf(
                    "PORT" to "9090",
                    "LIMEN_JWT_SECRET" to "custom-test-signing-key",
                    "LIMEN_TOKEN_TTL_MINUTES" to "30",
                    "LIMEN_PBKDF2_ITERATIONS" to "10000",
                    "LIMEN_DEMO_PASSWORD" to "custom-demo-pass",
                    "LIMEN_APPROVAL_WINDOW_SECONDS" to "45",
                    "LIMEN_PAYMENT_WINDOW_SECONDS" to "90",
                ),
            )

        assertEquals(9090, config.port)
        assertEquals("custom-test-signing-key", config.jwtSecret)
        assertEquals(30L * 60_000L, config.tokenTtlMillis)
        assertEquals(10_000, config.passwordIterations)
        assertEquals("custom-demo-pass", config.demoPassword)
        assertEquals(TimeoutPolicy(45_000L, 90_000L), config.timeoutPolicy)
    }

    @Test
    fun toStringRedactsSecrets() {
        val config =
            ServerConfig(
                jwtSecret = "super-secret-value-123",
                passwordIterations = 1_000,
                demoPassword = "secret-demo-password",
            )

        val rendered = config.toString()
        assertFalse(rendered.contains("super-secret-value-123"))
        assertFalse(rendered.contains("secret-demo-password"))
    }

    @Test
    fun limenModuleAcceptsCustomConfigWithLowIterations() = testApplication {
        val testConfig =
            ServerConfig(
                jwtSecret = "test-signing-key-for-unit-tests",
                passwordIterations = 1_000,
            )

        application {
            limenModule(testConfig)
        }

        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
    }
}

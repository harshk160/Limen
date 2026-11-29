package io.github.harshk160.limen.data.source.remote

import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.util.Platform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionAndEndpointStoreTest {
    @Test
    fun sessionStoreManagesInMemoryLifecycleAndRedactsTokenInToString() {
        val store = SessionStore()
        assertNull(store.session.value)
        assertNull(store.currentToken())

        val secretJwt = "header.payload-secret-jwt-value.signature"
        store.signIn(
            token = secretJwt,
            userId = "u-buyer-1",
            displayName = "Buyer One",
            roles = setOf(UserRole.BUYER),
        )

        val active = store.session.value
        assertEquals("u-buyer-1", active?.userId)
        assertEquals("Buyer One", active?.displayName)
        assertEquals(setOf(UserRole.BUYER), active?.roles)
        assertEquals(secretJwt, store.currentToken())
        assertFalse(active.toString().contains(secretJwt))

        store.signOut()
        assertNull(store.session.value)
        assertNull(store.currentToken())
    }

    @Test
    fun serverEndpointStoreUsesPlatformDefaultsAndValidatesUpdates() {
        assertEquals("http://10.0.2.2:8080", defaultServerBaseUrl(Platform.Android))
        assertEquals("http://localhost:8080", defaultServerBaseUrl(Platform.Desktop))

        val store = ServerEndpointStore(initialUrl = DEFAULT_DESKTOP_SERVER_URL)
        assertEquals("http://localhost:8080", store.baseUrl.value)

        val updated = store.updateBaseUrl("https://limen.onrender.com")
        assertTrue(updated.isSuccess)
        assertEquals("https://limen.onrender.com", store.currentBaseUrl())

        val invalidUrls =
            listOf(
                "",
                "   ",
                "localhost:8080",
                "ftp://localhost:8080",
                "http://localhost:8080/",
                "https://limen.onrender.com/",
                "http://",
                "https://:8080",
                "http://local host:8080",
            )
        for (bad in invalidUrls) {
            val res = store.updateBaseUrl(bad)
            assertTrue(res.isFailure, "Expected rejection for invalid URL: '$bad'")
            assertEquals("https://limen.onrender.com", store.currentBaseUrl())
        }

        assertFailsWith<IllegalArgumentException> {
            ServerEndpointStore(initialUrl = "http://localhost:8080/")
        }
    }

    @Test
    fun apiExceptionFactoriesProduceUiSafeMessages() {
        val fallback = ApiException.httpFallback(502)
        assertEquals(502, fallback.statusCode)
        assertEquals("HTTP_502", fallback.code)
        assertEquals("Unexpected server response", fallback.message)

        val rawCause = IllegalStateException("internal socket trace token=abc123")
        val network = ApiException.networkError(rawCause)
        assertEquals(0, network.statusCode)
        assertEquals("NETWORK_ERROR", network.code)
        assertFalse(network.message.contains("abc123"))
        assertFalse(network.message.contains("socket trace"))
    }
}

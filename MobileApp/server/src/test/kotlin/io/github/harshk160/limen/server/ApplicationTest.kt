package io.github.harshk160.limen.server

import io.github.harshk160.limen.core.ErrorResponse
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class ApplicationTest {
    @Test
    fun healthReturnsOkJsonAndRequestId() = testApplication {
        application {
            module()
        }

        val response = client.get("/health")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("""{"status":"ok"}""", response.bodyAsText())
        val requestId = response.headers[HttpHeaders.XRequestId]
        assertNotNull(requestId)
        assertFalse(requestId.isBlank())
    }

    @Test
    fun unknownRouteReturnsErrorResponseShape() = testApplication {
        application {
            module()
        }

        val response = client.get("/unknown-route")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = Json.decodeFromString<ErrorResponse>(response.bodyAsText())
        assertEquals("NOT_FOUND", body.code)
        assertEquals("Route not found", body.message)
    }
}

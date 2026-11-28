package io.github.harshk160.limen.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ErrorResponseTest {
    @Test
    fun serializesAndDeserializesErrorResponse() {
        val error = ErrorResponse(code = "NOT_FOUND", message = "Resource not found")
        val json = Json.encodeToString(error)
        assertEquals("""{"code":"NOT_FOUND","message":"Resource not found"}""", json)
        assertEquals(error, Json.decodeFromString<ErrorResponse>(json))
    }
}

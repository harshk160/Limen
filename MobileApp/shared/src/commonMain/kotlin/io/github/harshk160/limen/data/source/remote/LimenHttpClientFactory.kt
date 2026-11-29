package io.github.harshk160.limen.data.source.remote

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Dedicated Ktor [HttpClient] factory for Limen backend calls.
 * Deliberately installs NO Ktor Logging plugin so JWTs, login passwords, and OTPs are never logged.
 */
object LimenHttpClientFactory {
    private const val CONNECT_TIMEOUT_MILLIS: Long = 10_000L
    private const val REQUEST_TIMEOUT_MILLIS: Long = 30_000L
    private const val SOCKET_TIMEOUT_MILLIS: Long = 30_000L

    val json: Json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

    fun create(): HttpClient = HttpClient { configureLimenClient() }

    internal fun create(engine: HttpClientEngine): HttpClient = HttpClient(engine) { configureLimenClient() }

    private fun HttpClientConfig<*>.configureLimenClient() {
        expectSuccess = false

        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
            requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            socketTimeoutMillis = SOCKET_TIMEOUT_MILLIS
        }

        install(ContentNegotiation) {
            json(json)
        }
    }
}

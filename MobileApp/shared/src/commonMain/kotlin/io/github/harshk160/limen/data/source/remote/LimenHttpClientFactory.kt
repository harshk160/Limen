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
    // Hosted free-tier backend sleeps after idle and takes ~83 s on cold start.
    internal const val CONNECT_TIMEOUT_MILLIS: Long = 20_000L
    internal const val REQUEST_TIMEOUT_MILLIS: Long = 100_000L
    internal const val SOCKET_TIMEOUT_MILLIS: Long = 100_000L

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

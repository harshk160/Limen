package io.github.harshk160.limen.data.source.remote

import io.github.harshk160.limen.util.Platform
import io.github.harshk160.limen.util.getPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val DEFAULT_ANDROID_SERVER_URL: String = "http://10.0.2.2:8080"
const val DEFAULT_DESKTOP_SERVER_URL: String = "http://localhost:8080"

fun defaultServerBaseUrl(platform: Platform = getPlatform()): String = when (platform) {
    Platform.Android -> DEFAULT_ANDROID_SERVER_URL

    Platform.Desktop,
    Platform.Ios,
    Platform.Web,
    -> DEFAULT_DESKTOP_SERVER_URL
}

/**
 * In-memory base URL for the Limen backend, editable at runtime (e.g. from the login screen).
 */
class ServerEndpointStore(
    initialUrl: String = defaultServerBaseUrl(),
) {
    init {
        validateBaseUrl(initialUrl).getOrThrow()
    }

    private val _baseUrl = MutableStateFlow(initialUrl)
    val baseUrl: StateFlow<String> = _baseUrl.asStateFlow()

    fun currentBaseUrl(): String = _baseUrl.value

    fun updateBaseUrl(url: String): Result<String> = validateBaseUrl(url).onSuccess { valid ->
        _baseUrl.value = valid
    }

    companion object {
        fun validateBaseUrl(url: String): Result<String> {
            if (url.isBlank()) {
                return Result.failure(IllegalArgumentException("Server URL must not be blank"))
            }
            if (url.any { it.isWhitespace() }) {
                return Result.failure(IllegalArgumentException("Server URL must not contain whitespace"))
            }
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return Result.failure(IllegalArgumentException("Server URL must start with http:// or https://"))
            }
            if (url.endsWith("/")) {
                return Result.failure(IllegalArgumentException("Server URL must not end with a trailing slash"))
            }
            val afterScheme = url.substringAfter("://")
            if (afterScheme.isEmpty() || afterScheme.startsWith("/") || afterScheme.startsWith(":")) {
                return Result.failure(IllegalArgumentException("Server URL must include a host"))
            }
            return Result.success(url)
        }
    }
}

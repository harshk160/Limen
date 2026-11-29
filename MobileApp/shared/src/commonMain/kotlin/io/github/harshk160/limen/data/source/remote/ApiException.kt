package io.github.harshk160.limen.data.source.remote

/**
 * Typed error returned by [LimenApiClient] for non-2xx HTTP responses and network failures.
 * UI-safe [message] never exposes raw stack traces or sensitive payloads.
 */
class ApiException(
    val statusCode: Int,
    val code: String,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    companion object {
        const val CODE_NETWORK_ERROR: String = "NETWORK_ERROR"
        const val DEFAULT_UNEXPECTED_MESSAGE: String = "Unexpected server response"
        const val DEFAULT_NETWORK_MESSAGE: String =
            "Unable to reach the server. Check your connection and server URL."

        fun httpFallback(statusCode: Int): ApiException = ApiException(
            statusCode = statusCode,
            code = "HTTP_$statusCode",
            message = DEFAULT_UNEXPECTED_MESSAGE,
        )

        fun networkError(cause: Throwable? = null): ApiException = ApiException(
            statusCode = 0,
            code = CODE_NETWORK_ERROR,
            message = DEFAULT_NETWORK_MESSAGE,
            cause = cause,
        )
    }
}

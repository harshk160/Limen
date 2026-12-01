package io.github.harshk160.limen.payment

import io.github.harshk160.limen.core.domain.ReportedUpiResult

private const val MAX_TRANSACTION_REF_LENGTH: Int = 64

data class ParsedUpiResponse(
    val result: ReportedUpiResult,
    val transactionRef: String?,
)

/**
 * Pure parser for Android UPI intent `response` extras (`key=value&key=value`).
 *
 * Never logs or preserves the raw response string. A UPI app's `SUCCESS` is treated strictly as a
 * client-side report; only the backend determines verified payment state.
 */
fun parseUpiResponse(
    activityOk: Boolean,
    response: String?,
): ParsedUpiResponse {
    if (response.isNullOrBlank()) {
        return ParsedUpiResponse(
            result = ReportedUpiResult.NO_RESPONSE,
            transactionRef = null,
        )
    }

    val params = linkedMapOf<String, String>()
    for (segment in response.split('&')) {
        val separatorIndex = segment.indexOf('=')
        if (separatorIndex <= 0) continue

        val key = segment.substring(0, separatorIndex).trim().lowercase()
        if (key.isEmpty() || params.containsKey(key)) continue

        val value = segment.substring(separatorIndex + 1).trim()
        params[key] = value
    }

    // Response payload is parsed even when activityOk is false; missing/unrecognized status
    // always yields NO_RESPONSE (never assumed success or failure).
    val statusValue = params["status"]?.uppercase()
    val result =
        when (statusValue) {
            "SUCCESS", "SUCCESSFUL" -> ReportedUpiResult.SUCCESS
            "FAILURE", "FAILED", "FAIL" -> ReportedUpiResult.FAILURE
            "SUBMITTED", "PENDING" -> ReportedUpiResult.SUBMITTED
            else -> ReportedUpiResult.NO_RESPONSE
        }

    val transactionRef =
        listOf("txnref", "txnid", "approvalrefno")
            .firstNotNullOfOrNull { key ->
                params[key]?.takeIf { it.isNotBlank() }
            }
            ?.take(MAX_TRANSACTION_REF_LENGTH)

    // Keep activityOk referenced without discarding a valid parsed payload.
    return if (!activityOk && params.isEmpty()) {
        ParsedUpiResponse(result = ReportedUpiResult.NO_RESPONSE, transactionRef = null)
    } else {
        ParsedUpiResponse(result = result, transactionRef = transactionRef)
    }
}

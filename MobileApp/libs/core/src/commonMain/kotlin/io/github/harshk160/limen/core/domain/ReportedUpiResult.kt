package io.github.harshk160.limen.core.domain

import kotlinx.serialization.Serializable

@Serializable
enum class ReportedUpiResult {
    SUCCESS,
    FAILURE,
    SUBMITTED,
    NO_RESPONSE,
}

package io.github.harshk160.limen.payment

import androidx.compose.runtime.staticCompositionLocalOf

sealed interface UpiLaunchResult {
    data class Returned(
        val activityOk: Boolean,
        val response: String?,
    ) : UpiLaunchResult {
        override fun toString(): String =
            "Returned(activityOk=$activityOk, response=${if (response != null) "<redacted>" else "null"})"
    }

    data object NoUpiApp : UpiLaunchResult
}

/**
 * Platform seam for launching a `upi://pay?...` intent.
 * A `null` [LocalUpiLauncher] (e.g. Desktop or platforms without UPI support) behaves like
 * [UpiLaunchResult.NoUpiApp].
 */
interface UpiLauncher {
    fun launch(
        uri: String,
        onResult: (UpiLaunchResult) -> Unit,
    )
}

val LocalUpiLauncher = staticCompositionLocalOf<UpiLauncher?> { null }

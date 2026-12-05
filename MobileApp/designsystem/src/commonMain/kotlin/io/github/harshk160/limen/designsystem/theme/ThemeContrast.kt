package io.github.harshk160.limen.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Computes the WCAG 2.1 contrast ratio between two opaque ARGB/RGB hex colors (e.g. `0xFF7A1C32L`).
 */
fun contrastRatio(
    foregroundHex: Long,
    backgroundHex: Long,
): Double {
    val l1 = relativeLuminance(foregroundHex)
    val l2 = relativeLuminance(backgroundHex)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

/**
 * Computes the WCAG 2.1 contrast ratio between two opaque Compose [Color] values.
 */
fun contrastRatio(
    foreground: Color,
    background: Color,
): Double {
    val l1 = relativeLuminance(foreground.red.toDouble(), foreground.green.toDouble(), foreground.blue.toDouble())
    val l2 = relativeLuminance(background.red.toDouble(), background.green.toDouble(), background.blue.toDouble())
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

internal fun relativeLuminance(argbHex: Long): Double {
    val r = ((argbHex shr 16) and 0xFFL).toDouble() / 255.0
    val g = ((argbHex shr 8) and 0xFFL).toDouble() / 255.0
    val b = (argbHex and 0xFFL).toDouble() / 255.0
    return relativeLuminance(r, g, b)
}

private fun relativeLuminance(
    r: Double,
    g: Double,
    b: Double,
): Double = 0.2126 * linearizeChannel(r) + 0.7152 * linearizeChannel(g) + 0.0722 * linearizeChannel(b)

private fun linearizeChannel(channel: Double): Double =
    if (channel <= 0.04045) {
        channel / 12.92
    } else {
        ((channel + 0.055) / 1.055).pow(2.4)
    }

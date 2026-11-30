package io.github.harshk160.limen.core.geo

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS_METERS: Double = 6_371_000.0
private const val DEGREES_TO_RADIANS: Double = PI / 180.0
private const val METERS_PER_KILOMETER: Int = 1_000

/**
 * Great-circle distance in metres between two WGS-84 coordinates using the haversine formula,
 * rounded to the nearest metre.
 */
fun distanceMeters(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double,
): Int {
    val dLat = (lat2 - lat1) * DEGREES_TO_RADIANS
    val dLon = (lon2 - lon1) * DEGREES_TO_RADIANS
    val rLat1 = lat1 * DEGREES_TO_RADIANS
    val rLat2 = lat2 * DEGREES_TO_RADIANS

    val sinHalfLat = sin(dLat / 2.0)
    val sinHalfLon = sin(dLon / 2.0)
    val a = (sinHalfLat * sinHalfLat + cos(rLat1) * cos(rLat2) * sinHalfLon * sinHalfLon).coerceIn(0.0, 1.0)
    val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))

    return (EARTH_RADIUS_METERS * c).roundToInt()
}

/**
 * Formats a non-negative distance in metres: `"85 m"` below 1000 m, otherwise one decimal place
 * in kilometres (e.g. `1000 -> "1.0 km"`, `1249 -> "1.2 km"`).
 */
fun formatDistance(meters: Int): String {
    require(meters >= 0) { "Distance in meters must be non-negative, got $meters" }
    if (meters < METERS_PER_KILOMETER) {
        return "$meters m"
    }
    val tenthsOfKm = (meters.toLong() + 50L) / 100L
    val wholeKm = tenthsOfKm / 10L
    val decimalDigit = tenthsOfKm % 10L
    return "$wholeKm.$decimalDigit km"
}

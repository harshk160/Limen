package io.github.harshk160.limen.core.geo

import io.github.harshk160.limen.core.domain.CampusLocation
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GeoDistanceTest {
    @Test
    fun samePointIsZeroMeters() {
        val meters =
            distanceMeters(
                CampusLocation.CAMPUS_CENTER_LATITUDE,
                CampusLocation.CAMPUS_CENTER_LONGITUDE,
                CampusLocation.CAMPUS_CENTER_LATITUDE,
                CampusLocation.CAMPUS_CENTER_LONGITUDE,
            )
        assertEquals(0, meters)
    }

    @Test
    fun twoThousandthsDegreeLatitudeIsAbout222Meters() {
        val meters =
            distanceMeters(
                CampusLocation.CAMPUS_CENTER_LATITUDE,
                CampusLocation.CAMPUS_CENTER_LONGITUDE,
                CampusLocation.CAMPUS_CENTER_LATITUDE + 0.002,
                CampusLocation.CAMPUS_CENTER_LONGITUDE,
            )
        assertTrue(abs(meters - 222) <= 2, "Expected ~222 m (±2 m), got $meters m")
    }

    @Test
    fun distanceIsSymmetric() {
        val forward = distanceMeters(30.7333, 76.7794, 30.7378, 76.7841)
        val reverse = distanceMeters(30.7378, 76.7841, 30.7333, 76.7794)
        assertEquals(forward, reverse)
        assertTrue(forward > 0)
    }

    @Test
    fun oneDegreeLatitudeIsAbout111195Meters() {
        val meters = distanceMeters(30.0, 76.0, 31.0, 76.0)
        assertTrue(abs(meters - 111_195) <= 100, "Expected ~111195 m (±100 m), got $meters m")
    }

    @Test
    fun formatDistanceHandlesMetersAndKilometers() {
        assertEquals("0 m", formatDistance(0))
        assertEquals("85 m", formatDistance(85))
        assertEquals("999 m", formatDistance(999))
        assertEquals("1.0 km", formatDistance(1_000))
        assertEquals("1.2 km", formatDistance(1_249))
        assertEquals("12.5 km", formatDistance(12_500))
    }

    @Test
    fun formatDistanceRejectsNegativeValues() {
        assertFailsWith<IllegalArgumentException> {
            formatDistance(-1)
        }
    }
}

package com.activa73.evdata.domain.util

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoTest {

    @Test
    fun `same point has zero distance`() {
        assertEquals(0.0, Geo.distanceMeters(48.8566, 2.3522, 48.8566, 2.3522), 1e-6)
    }

    @Test
    fun `paris to lyon is about 392 km`() {
        val distance = Geo.distanceMeters(48.8566, 2.3522, 45.7640, 4.8357)
        assertEquals(392_000.0, distance, 10_000.0)
    }

    @Test
    fun `two points 100m apart are within match radius`() {
        val distance = Geo.distanceMeters(48.8566, 2.3522, 48.8575, 2.3522)
        assertEquals(true, distance in 50.0..150.0)
    }
}

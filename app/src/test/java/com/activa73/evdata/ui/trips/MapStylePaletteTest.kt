package com.activa73.evdata.ui.trips

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapStylePaletteTest {

    @Test
    fun `speed and elevation gradients have at least ten distinct colors`() {
        assertTrue(MapStylePalette.SPEED_COLORS.size >= 10)
        assertTrue(MapStylePalette.ELEV_COLORS.size >= 10)
        assertEquals(
            MapStylePalette.SPEED_COLORS.size,
            MapStylePalette.SPEED_COLORS.distinct().size,
        )
        assertEquals(
            MapStylePalette.ELEV_COLORS.size,
            MapStylePalette.ELEV_COLORS.distinct().size,
        )
    }

    @Test
    fun `speed gradient spans the trip range from slowest to fastest`() {
        val minSpeed = 10.0
        val maxSpeed = 110.0
        val sampled = (0..MapStylePalette.SPEED_COLORS.size - 1).map { index ->
            val speed = minSpeed + (maxSpeed - minSpeed) * index / (MapStylePalette.SPEED_COLORS.size - 1)
            MapStylePalette.speedColor(
                speedKmh = speed,
                minSpeedKmh = minSpeed,
                maxSpeedKmh = maxSpeed,
            )
        }

        assertEquals(MapStylePalette.SPEED_COLORS, sampled)
    }

    @Test
    fun `speed and elevation colors are clamped at both ends`() {
        assertEquals(
            MapStylePalette.SPEED_COLORS.first(),
            MapStylePalette.speedColor(0.0, minSpeedKmh = 20.0, maxSpeedKmh = 90.0),
        )
        assertEquals(
            MapStylePalette.SPEED_COLORS.last(),
            MapStylePalette.speedColor(130.0, minSpeedKmh = 20.0, maxSpeedKmh = 90.0),
        )
        assertEquals(
            MapStylePalette.ELEV_COLORS.first(),
            MapStylePalette.elevationColor(0.0, 0.0, 100.0),
        )
        assertEquals(
            MapStylePalette.ELEV_COLORS.last(),
            MapStylePalette.elevationColor(100.0, 0.0, 100.0),
        )
    }

    @Test
    fun `elevation gradient uses every color between min and max`() {
        val count = MapStylePalette.ELEV_COLORS.size
        val sampled = (0..count - 1).map { index ->
            val altitude = 100.0 * index / (count - 1)
            MapStylePalette.elevationColor(altitude, 0.0, 100.0)
        }

        assertEquals(MapStylePalette.ELEV_COLORS, sampled)
    }

    @Test
    fun `power maps traction positive and regen negative`() {
        assertEquals(MapStylePalette.CONSO_POSITIVE, MapStylePalette.powerColor(12.0))
        assertEquals(MapStylePalette.CONSO_REGEN, MapStylePalette.powerColor(-8.0))
        assertEquals(MapStylePalette.CONSO_NEUTRAL, MapStylePalette.powerColor(0.0))
        assertEquals(MapStylePalette.CONSO_NEUTRAL, MapStylePalette.powerColor(null))
        assertEquals("#1E88E5", MapStylePalette.CONSO_NEUTRAL)
    }
}

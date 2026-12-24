package com.activa73.evdata.ui.trips

import org.junit.Assert.assertEquals
import org.junit.Test

class MapStylePaletteTest {

    @Test
    fun `speed thresholds follow green yellow orange red`() {
        assertEquals(MapStylePalette.SPEED_LOW, MapStylePalette.speedColor(49.9))
        assertEquals(MapStylePalette.SPEED_MID, MapStylePalette.speedColor(50.0))
        assertEquals(MapStylePalette.SPEED_HIGH, MapStylePalette.speedColor(95.0))
        assertEquals(MapStylePalette.SPEED_MAX, MapStylePalette.speedColor(111.0))
    }

    @Test
    fun `power maps traction positive and regen negative`() {
        assertEquals(MapStylePalette.CONSO_POSITIVE, MapStylePalette.powerColor(12.0))
        assertEquals(MapStylePalette.CONSO_REGEN, MapStylePalette.powerColor(-8.0))
        assertEquals(MapStylePalette.CONSO_NEUTRAL, MapStylePalette.powerColor(0.0))
        assertEquals(MapStylePalette.CONSO_NEUTRAL, MapStylePalette.powerColor(null))
    }

    @Test
    fun `elevation maps proportionally between min and max`() {
        assertEquals(MapStylePalette.ELEV_LOW, MapStylePalette.elevationColor(0.0, 0.0, 100.0))
        assertEquals(MapStylePalette.ELEV_MID, MapStylePalette.elevationColor(40.0, 0.0, 100.0))
        assertEquals(MapStylePalette.ELEV_HIGH, MapStylePalette.elevationColor(60.0, 0.0, 100.0))
        assertEquals(MapStylePalette.ELEV_TOP, MapStylePalette.elevationColor(90.0, 0.0, 100.0))
    }
}

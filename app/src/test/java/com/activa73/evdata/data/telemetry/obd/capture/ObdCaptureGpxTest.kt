package com.activa73.evdata.data.telemetry.obd.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdCaptureGpxTest {

    @Test
    fun `genere une trace gpx avec altitude et vitesse`() {
        val gpx = ObdCaptureGpx.build(
            listOf(
                ObdCaptureGpsPoint(
                    timestampMillis = 1_767_225_600_000L,
                    latitude = 48.8566,
                    longitude = 2.3522,
                    altitudeM = 35.0,
                    speedMps = 12.5,
                ),
                ObdCaptureGpsPoint(
                    timestampMillis = 1_767_225_601_000L,
                    latitude = 48.8570,
                    longitude = 2.3530,
                ),
            ),
        )

        assertTrue(gpx.contains("""<gpx version="1.1" creator="EV Data""""))
        assertTrue(gpx.contains("""<trkpt lat="48.8566000" lon="2.3522000">"""))
        assertTrue(gpx.contains("<ele>35.00</ele>"))
        assertTrue(gpx.contains("<speed>12.500</speed>"))
        assertTrue(gpx.contains("2026-01-01T00:00:00Z"))
        assertTrue(gpx.contains("2026-01-01T00:00:01Z"))
        assertTrue(gpx.contains("""<trkpt lat="48.8570000" lon="2.3530000">"""))
        assertTrue(gpx.contains("</trkseg>"))
        assertTrue(gpx.contains("</gpx>"))
    }

    @Test
    fun `omet altitude et vitesse absentes`() {
        val gpx = ObdCaptureGpx.build(
            listOf(
                ObdCaptureGpsPoint(
                    timestampMillis = 1_767_225_600_000L,
                    latitude = 48.8566,
                    longitude = 2.3522,
                ),
            ),
        )

        assertFalse(gpx.contains("<ele>"))
        assertFalse(gpx.contains("<speed>"))
        assertTrue(gpx.contains("<time>2026-01-01T00:00:00Z</time>"))
    }
}

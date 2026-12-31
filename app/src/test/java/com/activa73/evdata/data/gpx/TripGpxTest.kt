package com.activa73.evdata.data.gpx

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class TripGpxTest {

    private val trip = Trip(
        summary = TripSummary(
            id = "trip-1",
            vehicleProfileId = "r5-52",
            vehicleProfileName = "R5 52 kWh Evolution",
            batteryCapacityKwh = 52.0,
            startTime = Instant.parse("2026-12-31T09:30:15Z"),
        ),
        points = listOf(
            TripPoint(
                sequence = 0,
                latitude = 48.8566,
                longitude = 2.3522,
                speedKmh = 36.0,
                altitudeMeters = 35.0,
                powerKw = null,
                timestamp = Instant.parse("2026-12-31T09:30:15Z"),
            ),
            TripPoint(
                sequence = 1,
                latitude = 48.8570,
                longitude = 2.3530,
                speedKmh = 54.0,
                altitudeMeters = null,
                powerKw = null,
                timestamp = Instant.parse("2026-12-31T09:30:16Z"),
            ),
        ),
    )

    @Test
    fun `genere un gpx de trajet au format gpx 1_1`() {
        val gpx = TripGpx.build(trip)

        assertTrue(gpx.contains("""<gpx version="1.1" creator="EV Data""""))
        assertTrue(gpx.contains("<name>R5 52 kWh Evolution</name>"))
        assertTrue(gpx.contains("""<trkpt lat="48.8566000" lon="2.3522000">"""))
        assertTrue(gpx.contains("<ele>35.00</ele>"))
        assertTrue(gpx.contains("<speed>10.000</speed>"))
        assertTrue(gpx.contains("<time>2026-12-31T09:30:15Z</time>"))
        assertTrue(gpx.contains("""<trkpt lat="48.8570000" lon="2.3530000">"""))
        assertTrue(gpx.contains("<speed>15.000</speed>"))
        assertFalse(gpx.contains("<ele>\n"))
        assertTrue(gpx.contains("</trkseg>"))
        assertTrue(gpx.contains("</gpx>"))
    }

    @Test
    fun `nom de fichier gpx base sur l heure de debut`() {
        assertEquals(
            "ev-data-trip-20261231-093015.gpx",
            TripGpx.fileName(trip, ZoneId.of("UTC")),
        )
    }
}

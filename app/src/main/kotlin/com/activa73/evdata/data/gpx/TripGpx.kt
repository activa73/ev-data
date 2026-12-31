package com.activa73.evdata.data.gpx

import com.activa73.evdata.domain.model.Trip
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Export GPX d'un trajet, au même format que la capture GPS OBD. */
object TripGpx {
    private val fileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    fun build(trip: Trip): String = GpxExport.build(
        points = trip.points.map { point ->
            GpxPoint(
                timestampMillis = point.timestamp.toEpochMilliseconds(),
                latitude = point.latitude,
                longitude = point.longitude,
                altitudeM = point.altitudeMeters,
                speedMps = point.speedKmh / 3.6,
            )
        },
        trackName = trip.summary.vehicleProfileName.ifBlank { "EV Data trajet" },
    )

    fun fileName(trip: Trip, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val start = Instant.ofEpochMilli(trip.summary.startTime.toEpochMilliseconds())
            .atZone(zoneId)
        return "ev-data-trip-${fileNameFormatter.format(start)}.gpx"
    }
}

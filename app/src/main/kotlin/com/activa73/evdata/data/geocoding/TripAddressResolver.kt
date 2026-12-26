package com.activa73.evdata.data.geocoding

import com.activa73.evdata.domain.model.Trip
import java.util.Locale
import javax.inject.Inject

data class TripAddresses(
    val start: String,
    val end: String,
)

/** Résout les adresses de départ et d'arrivée d'un trajet depuis ses points GPS. */
class TripAddressResolver @Inject constructor(
    private val reverseGeocoder: ReverseGeocoder,
) {
    fun fallback(trip: Trip): TripAddresses {
        val points = trip.points.sortedBy { it.sequence }
        val finished = trip.summary.endTime != null
        return TripAddresses(
            start = points.firstOrNull()?.let { fallbackAddress(it.latitude, it.longitude) }
                ?: NO_POINT,
            end = when {
                !finished -> IN_PROGRESS
                else -> points.lastOrNull()?.let { fallbackAddress(it.latitude, it.longitude) }
                    ?: NO_POINT
            },
        )
    }

    suspend fun resolve(trip: Trip): TripAddresses {
        val points = trip.points.sortedBy { it.sequence }
        val startPoint = points.firstOrNull()
        val endPoint = points.lastOrNull()
        val startAddress = startPoint?.let { point ->
            reverseGeocoder.resolve(point.latitude, point.longitude)
                ?: fallbackAddress(point.latitude, point.longitude)
        } ?: NO_POINT
        val endAddress = when {
            trip.summary.endTime == null -> IN_PROGRESS
            endPoint == null -> NO_POINT
            startPoint != null &&
                endPoint.latitude == startPoint.latitude &&
                endPoint.longitude == startPoint.longitude -> startAddress
            else -> reverseGeocoder.resolve(endPoint.latitude, endPoint.longitude)
                ?: fallbackAddress(endPoint.latitude, endPoint.longitude)
        }
        return TripAddresses(start = startAddress, end = endAddress)
    }

    private fun fallbackAddress(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.4f, %.4f", latitude, longitude)

    private companion object {
        const val NO_POINT = "Aucun point GPS enregistré"
        const val IN_PROGRESS = "Trajet en cours…"
    }
}

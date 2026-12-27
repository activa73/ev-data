package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.util.Geo

internal const val MIN_POWER_TRIPS_FOR_CONSUMPTION_CHART = 2
private const val MIN_SEGMENT_KM = 0.001

data class ConsumptionSegment(
    val distanceKm: Double,
    val energyKwh: Double,
)

data class PowerConsumptionSummary(
    val consumptionKwh100Km: Double?,
    val distanceKm: Double,
    val energyKwh: Double,
    val poweredTripCount: Int,
)

/**
 * Énergie et distance par segment GPS, lorsque la puissance est connue sur les
 * deux points encadrants. Les segments nuls ou sans puissance sont ignorés.
 */
fun consumptionSegments(points: List<TripPoint>): List<ConsumptionSegment> {
    if (points.size < 2) return emptyList()
    val segments = ArrayList<ConsumptionSegment>(points.size - 1)
    for (index in 1 until points.size) {
        val previous = points[index - 1]
        val current = points[index]
        val previousPower = previous.powerKw ?: continue
        val currentPower = current.powerKw ?: continue
        if (!previousPower.isFinite() || !currentPower.isFinite()) continue
        val dtSec = (
            current.timestamp.toEpochMilliseconds() -
                previous.timestamp.toEpochMilliseconds()
            ) / 1_000.0
        if (dtSec <= 0.0) continue
        val distanceKm = Geo.distanceMeters(
            previous.latitude,
            previous.longitude,
            current.latitude,
            current.longitude,
        ) / 1_000.0
        if (!distanceKm.isFinite() || distanceKm < MIN_SEGMENT_KM) continue
        val averagePowerKw = (previousPower + currentPower) / 2.0
        segments += ConsumptionSegment(
            distanceKm = distanceKm,
            energyKwh = averagePowerKw * dtSec / 3600.0,
        )
    }
    return segments
}

/**
 * Consommation (kWh/100 km) pondérée par la distance des segments GPS dotés
 * d'une puissance. Les trajets sans segment exploitable ne sont pas comptés.
 */
fun computePowerConsumption(trips: List<Trip>): PowerConsumptionSummary {
    var distanceKm = 0.0
    var energyKwh = 0.0
    var poweredTripCount = 0
    trips.forEach { trip ->
        val segments = consumptionSegments(trip.points)
        if (segments.isNotEmpty()) poweredTripCount += 1
        segments.forEach { segment ->
            distanceKm += segment.distanceKm
            energyKwh += segment.energyKwh
        }
    }
    val consumption = if (distanceKm > 0.0 && energyKwh.isFinite()) {
        (energyKwh / distanceKm * 100.0).takeIf { it.isFinite() }
    } else {
        null
    }
    return PowerConsumptionSummary(
        consumptionKwh100Km = consumption,
        distanceKm = distanceKm,
        energyKwh = energyKwh,
        poweredTripCount = poweredTripCount,
    )
}

fun isPowerConsumptionChartAvailable(poweredTripCount: Int): Boolean =
    poweredTripCount >= MIN_POWER_TRIPS_FOR_CONSUMPTION_CHART

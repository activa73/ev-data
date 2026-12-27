package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.usecase.resolveTripEnergy
import com.activa73.evdata.domain.util.Geo
import kotlinx.datetime.Instant

internal const val DEFAULT_SPARKLINE_POINTS = 64
private const val MIN_SEGMENT_KM = 0.001

internal data class ConsumptionSegment(
    val distanceKm: Double,
    val energyKwh: Double,
)

data class ConsumptionSeries(
    val valuesKwh100Km: List<Double>,
)

data class SinceLastChargeSummary(
    val tripCount: Int,
    val distanceKm: Double,
    val durationSec: Long,
    val energyKwh: Double?,
    val consumptionKwh100Km: Double?,
    val costEur: Double,
    val chargedAt: Instant,
    val series: ConsumptionSeries?,
)

/**
 * Énergie et distance par segment GPS, lorsque la puissance est connue sur les
 * deux points encadrants. Les segments nuls ou sans puissance sont ignorés.
 */
internal fun consumptionSegments(points: List<TripPoint>): List<ConsumptionSegment> {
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
 * Rééchantillonne les segments en au plus [maxPoints] valeurs de consommation
 * (kWh/100 km), pondérées par la distance pour lisser les micro-variations GPS.
 */
internal fun buildConsumptionSeries(
    segments: List<ConsumptionSegment>,
    maxPoints: Int = DEFAULT_SPARKLINE_POINTS,
): ConsumptionSeries? {
    val usable = segments.filter {
        it.distanceKm > 0.0 &&
            it.distanceKm.isFinite() &&
            it.energyKwh.isFinite()
    }
    if (usable.size < 2) return null
    val totalDistanceKm = usable.sumOf { it.distanceKm }
    if (totalDistanceKm <= 0.0) return null
    val maxBins = maxPoints.coerceAtLeast(2)
    val targetBinKm = totalDistanceKm / maxBins
    val values = mutableListOf<Double>()
    var binEnergyKwh = 0.0
    var binDistanceKm = 0.0
    for (segment in usable) {
        binEnergyKwh += segment.energyKwh
        binDistanceKm += segment.distanceKm
        if (binDistanceKm >= targetBinKm - 1e-12) {
            val value = binEnergyKwh / binDistanceKm * 100.0
            if (value.isFinite()) values += value
            binEnergyKwh = 0.0
            binDistanceKm = 0.0
        }
    }
    if (binDistanceKm > 1e-12) {
        val value = binEnergyKwh / binDistanceKm * 100.0
        if (value.isFinite()) values += value
    }
    if (values.size < 2) return null
    return ConsumptionSeries(valuesKwh100Km = values)
}

internal fun computeConsumptionSeries(
    points: List<TripPoint>,
    maxPoints: Int = DEFAULT_SPARKLINE_POINTS,
): ConsumptionSeries? = buildConsumptionSeries(consumptionSegments(points), maxPoints)

/** Consommation nette moyenne pondérée par la distance des trajets terminés. */
internal fun computeReferenceConsumptionKwh100Km(trips: List<Trip>): Double? {
    var distanceKm = 0.0
    var energyKwh = 0.0
    trips.forEach { trip ->
        if (trip.summary.endTime == null) return@forEach
        val distance = trip.metrics.distanceKm
        if (!distance.isFinite() || distance <= 0.0) return@forEach
        val netEnergy = resolveTripEnergy(trip).netKwh ?: return@forEach
        if (!netEnergy.isFinite() || netEnergy <= 0.0) return@forEach
        distanceKm += distance
        energyKwh += netEnergy
    }
    return if (distanceKm > 0.0 && energyKwh > 0.0) {
        energyKwh / distanceKm * 100.0
    } else {
        null
    }
}

/**
 * Agrège les trajets terminés effectués depuis la dernière recharge. La recharge
 * la plus récente par heure de début sert de borne (fin si terminée, sinon début).
 * Retourne null sans recharge ou sans trajet depuis celle-ci.
 */
internal fun computeSinceLastCharge(
    items: List<TripItem>,
    charges: List<Charge>,
): SinceLastChargeSummary? {
    val lastCharge = charges.maxByOrNull { it.startTime } ?: return null
    val cutoff = lastCharge.endTime ?: lastCharge.startTime
    val relevant = items.filter { item ->
        val summary = item.trip.summary
        summary.endTime != null &&
            summary.startTime >= cutoff
    }.sortedBy { it.trip.summary.startTime }
    if (relevant.isEmpty()) return null

    val distanceKm = relevant.sumOf { it.trip.metrics.distanceKm.coerceAtLeast(0.0) }
    val durationSec = relevant.sumOf { it.trip.metrics.durationSec.coerceAtLeast(0L) }
    var totalEnergyKwh = 0.0
    var hasEnergy = false
    relevant.forEach { item ->
        val energy = resolveTripEnergy(item.trip).netKwh
        if (energy != null && energy.isFinite()) {
            totalEnergyKwh += energy.coerceAtLeast(0.0)
            hasEnergy = true
        }
    }
    val energyKwh = if (hasEnergy) totalEnergyKwh else null
    val costEur = relevant.sumOf {
        (it.trip.metrics.estimatedCostEur ?: 0.0).coerceAtLeast(0.0)
    }
    val segments = relevant.flatMap { consumptionSegments(it.trip.points) }
    return SinceLastChargeSummary(
        tripCount = relevant.size,
        distanceKm = distanceKm,
        durationSec = durationSec,
        energyKwh = energyKwh,
        consumptionKwh100Km = if (energyKwh != null && distanceKm > 0.0) {
            energyKwh / distanceKm * 100.0
        } else {
            null
        },
        costEur = costEur,
        chargedAt = cutoff,
        series = buildConsumptionSeries(segments),
    )
}

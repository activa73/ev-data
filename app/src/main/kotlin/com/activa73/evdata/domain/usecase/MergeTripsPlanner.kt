package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripPoint
import kotlinx.datetime.Instant

const val MERGE_GAP_WARNING_SECONDS = 30 * 60L

data class MergeTripsPreview(
    val keptTripId: String,
    val removedTripId: String,
    val startTime: Instant,
    val endTime: Instant,
    val distanceKm: Double,
    val pointCount: Int,
    val gapSec: Long,
    val requiresGapWarning: Boolean,
)

data class MergedTripsPlan(
    val keptTripId: String,
    val removedTripId: String,
    /** Trajet fusionné avant recalcul de la consommation et du coût. */
    val mergedTrip: Trip,
    val preview: MergeTripsPreview,
)

sealed interface MergeTripsPlanResult {
    data class Success(val plan: MergedTripsPlan) : MergeTripsPlanResult
    data class Failure(val message: String) : MergeTripsPlanResult
}

/**
 * Planifie la fusion manuelle de deux trajets finalisés.
 * Le trajet le plus ancien est conservé ; la durée couvre le début du premier
 * jusqu'à la fin du second, écart inclus.
 */
fun planTripMerge(
    tripA: Trip,
    tripB: Trip,
    gapWarningThresholdSec: Long = MERGE_GAP_WARNING_SECONDS,
): MergeTripsPlanResult {
    if (tripA.summary.id == tripB.summary.id) {
        return MergeTripsPlanResult.Failure("Sélectionnez deux trajets différents.")
    }
    if (tripA.summary.endTime == null || tripB.summary.endTime == null) {
        return MergeTripsPlanResult.Failure("Sélectionnez uniquement des trajets terminés.")
    }
    if (tripA.summary.vehicleProfileId != tripB.summary.vehicleProfileId) {
        return MergeTripsPlanResult.Failure(
            "Impossible de fusionner des trajets de profils véhicule différents.",
        )
    }

    val (first, second) = listOf(tripA, tripB).sortedWith(
        compareBy({ it.summary.startTime }, { it.summary.id }),
    )
    val mergedStart = first.summary.startTime
    val firstEnd = requireNotNull(first.summary.endTime)
    val secondEnd = requireNotNull(second.summary.endTime)
    val mergedEnd = maxOf(firstEnd, secondEnd)
    val durationSec = ((mergedEnd.toEpochMilliseconds() - mergedStart.toEpochMilliseconds()) / 1_000L)
        .coerceAtLeast(0L)
    val distanceKm = first.metrics.distanceKm + second.metrics.distanceKm
    val avgSpeedKmh = if (durationSec > 0L) {
        distanceKm / (durationSec / 3_600.0)
    } else {
        0.0
    }
    val points = mergePoints(first.points, second.points)
    val metrics = TripMetrics(
        distanceKm = distanceKm,
        durationSec = durationSec,
        avgSpeedKmh = avgSpeedKmh,
        maxSpeedKmh = maxOf(first.metrics.maxSpeedKmh, second.metrics.maxSpeedKmh),
        elevationGainM = first.metrics.elevationGainM + second.metrics.elevationGainM,
        elevationLossM = first.metrics.elevationLossM + second.metrics.elevationLossM,
        energyConsumedKwh = first.metrics.energyConsumedKwh + second.metrics.energyConsumedKwh,
        regeneratedKwh = first.metrics.regeneratedKwh + second.metrics.regeneratedKwh,
        avgBatteryTemperatureC = weightedTemperature(
            first.metrics.avgBatteryTemperatureC,
            first.metrics.distanceKm,
            second.metrics.avgBatteryTemperatureC,
            second.metrics.distanceKm,
        ),
        avgCabinTemperatureC = weightedTemperature(
            first.metrics.avgCabinTemperatureC,
            first.metrics.distanceKm,
            second.metrics.avgCabinTemperatureC,
            second.metrics.distanceKm,
        ),
        consumptionKwh100Km = null,
        estimatedCostEur = null,
        ecoScore = null,
    )
    val summary = first.summary.copy(
        startTime = mergedStart,
        endTime = mergedEnd,
        startBatteryPct = first.summary.startBatteryPct,
        endBatteryPct = second.summary.endBatteryPct,
        isSynced = false,
        deletedAt = null,
        duplicateOf = null,
    )
    val gapSec = (
        (second.summary.startTime.toEpochMilliseconds() - firstEnd.toEpochMilliseconds()) /
            1_000L
        ).coerceAtLeast(0L)
    val mergedTrip = Trip(
        summary = summary,
        metrics = metrics,
        points = points,
    )
    val preview = MergeTripsPreview(
        keptTripId = first.summary.id,
        removedTripId = second.summary.id,
        startTime = mergedStart,
        endTime = mergedEnd,
        distanceKm = distanceKm,
        pointCount = points.size,
        gapSec = gapSec,
        requiresGapWarning = gapSec > gapWarningThresholdSec,
    )
    return MergeTripsPlanResult.Success(
        MergedTripsPlan(
            keptTripId = first.summary.id,
            removedTripId = second.summary.id,
            mergedTrip = mergedTrip,
            preview = preview,
        ),
    )
}

private fun weightedTemperature(
    firstValue: Double?,
    firstWeight: Double,
    secondValue: Double?,
    secondWeight: Double,
): Double? {
    if (firstValue == null) return secondValue
    if (secondValue == null) return firstValue
    val w1 = firstWeight.coerceAtLeast(0.0)
    val w2 = secondWeight.coerceAtLeast(0.0)
    if (w1 + w2 <= 0.0) return (firstValue + secondValue) / 2.0
    return (firstValue * w1 + secondValue * w2) / (w1 + w2)
}

private fun mergePoints(
    firstPoints: List<TripPoint>,
    secondPoints: List<TripPoint>,
): List<TripPoint> {
    val sortedFirst = firstPoints.sortedBy { it.timestamp }
    val sortedSecond = secondPoints.sortedBy { it.timestamp }
    val combined = mutableListOf<TripPoint>()
    combined.addAll(sortedFirst)
    sortedSecond.forEachIndexed { index, point ->
        val previous = sortedFirst.lastOrNull()
        val exactJunctionDuplicate = index == 0 &&
            previous != null &&
            previous.timestamp == point.timestamp &&
            previous.latitude == point.latitude &&
            previous.longitude == point.longitude
        if (!exactJunctionDuplicate) combined.add(point)
    }
    return combined
        .sortedBy { it.timestamp }
        .mapIndexed { index, point -> point.copy(sequence = index) }
}

package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import javax.inject.Inject

data class RealRangeEstimate(
    val averageConsumptionKwh100Km: Double,
    val estimatedFullRangeKm: Double,
    val currentBatteryPct: Int?,
    val estimatedRemainingRangeKm: Double?,
    val displayedRangeKm: Double?,
    val tripCountUsed: Int,
    val distanceKmUsed: Double,
)

/** Estime l'autonomie réelle à partir de la consommation nette des trajets. */
class EstimateRealRangeUseCase @Inject constructor() {

    operator fun invoke(
        trips: List<Trip>,
        batteryCapacityKwh: Double,
        currentBatteryPct: Int?,
        displayedRangeKm: Double?,
    ): RealRangeEstimate? {
        if (batteryCapacityKwh <= 0.0) return null
        val usable = trips.mapNotNull { trip ->
            val distance = trip.metrics.distanceKm
            if (distance <= 0.0) return@mapNotNull null
            val netKwh = resolveTripEnergy(trip).netKwh ?: return@mapNotNull null
            if (netKwh <= 0.0) return@mapNotNull null
            Triple(distance, netKwh, trip)
        }
        val totalDistance = usable.sumOf { it.first }
        val totalNetEnergy = usable.sumOf { it.second }
        if (totalDistance <= 0.0 || totalNetEnergy <= 0.0) return null
        val consumption = totalNetEnergy / totalDistance * 100.0
        if (consumption <= 0.0) return null
        val fullRange = batteryCapacityKwh / consumption * 100.0
        return RealRangeEstimate(
            averageConsumptionKwh100Km = consumption,
            estimatedFullRangeKm = fullRange,
            currentBatteryPct = currentBatteryPct,
            estimatedRemainingRangeKm = currentBatteryPct
                ?.coerceIn(0, 100)
                ?.let { pct -> fullRange * pct / 100.0 },
            displayedRangeKm = displayedRangeKm,
            tripCountUsed = usable.size,
            distanceKmUsed = totalDistance,
        )
    }
}

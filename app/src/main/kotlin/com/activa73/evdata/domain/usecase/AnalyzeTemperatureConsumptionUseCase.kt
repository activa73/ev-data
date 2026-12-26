package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import javax.inject.Inject

enum class TemperatureBucket(val label: String) {
    COLD("Froid (< 10 °C)"),
    MILD("Tempéré (10–25 °C)"),
    HOT("Chaud (≥ 25 °C)"),
}

data class TemperatureConsumptionBucket(
    val bucket: TemperatureBucket,
    val tripCount: Int,
    val distanceKm: Double,
    val averageConsumptionKwh100Km: Double,
)

data class TemperatureConsumptionAnalysis(
    val buckets: List<TemperatureConsumptionBucket>,
    val tripCountWithTemperature: Int,
)

/** Compare la consommation moyenne des trajets selon la température batterie/habitacle. */
class AnalyzeTemperatureConsumptionUseCase @Inject constructor() {

    operator fun invoke(trips: List<Trip>): TemperatureConsumptionAnalysis {
        data class Sample(
            val bucket: TemperatureBucket,
            val distanceKm: Double,
            val consumptionKwh100Km: Double,
        )

        val samples = trips.mapNotNull { trip ->
            val temperature = trip.metrics.avgBatteryTemperatureC
                ?: trip.metrics.avgCabinTemperatureC
                ?: return@mapNotNull null
            val distance = trip.metrics.distanceKm
            if (distance <= 0.0) return@mapNotNull null
            val consumption = resolveTripEnergy(trip).consumptionKwh100Km
                ?: trip.metrics.consumptionKwh100Km
                ?: return@mapNotNull null
            if (!consumption.isFinite() || consumption <= 0.0) return@mapNotNull null
            val bucket = when {
                temperature < 10.0 -> TemperatureBucket.COLD
                temperature < 25.0 -> TemperatureBucket.MILD
                else -> TemperatureBucket.HOT
            }
            Sample(bucket, distance, consumption)
        }
        val buckets = TemperatureBucket.entries.mapNotNull { bucket ->
            val matching = samples.filter { it.bucket == bucket }
            if (matching.isEmpty()) return@mapNotNull null
            val totalDistance = matching.sumOf { it.distanceKm }
            val weightedConsumption = matching.sumOf { it.consumptionKwh100Km * it.distanceKm } /
                totalDistance
            TemperatureConsumptionBucket(
                bucket = bucket,
                tripCount = matching.size,
                distanceKm = totalDistance,
                averageConsumptionKwh100Km = weightedConsumption,
            )
        }
        return TemperatureConsumptionAnalysis(
            buckets = buckets,
            tripCountWithTemperature = samples.size,
        )
    }
}

package com.activa73.evdata.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/** Identité et contexte d'un trajet. Aucune annotation Room ici (Clean Architecture). */
data class TripSummary(
    val id: String,
    val vehicleProfileId: String,
    val vehicleProfileName: String,
    val batteryCapacityKwh: Double,
    val startTime: Instant,
    val endTime: Instant? = null,
    val startBatteryPct: Int? = null,
    val endBatteryPct: Int? = null,
    val category: String = "PERSO",
    val isSynced: Boolean = false,
    val createdAt: Instant = Clock.System.now(),
    val driverLabel: String? = null,
    val updatedAt: Instant = createdAt,
    val deletedAt: Instant? = null,
    val duplicateOf: String? = null,
    val telemetrySource: TelemetrySource? = null,
)

/** Métriques calculées, séparées de l'identité du trajet. */
data class TripMetrics(
    val distanceKm: Double = 0.0,
    val durationSec: Long = 0L,
    val avgSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val elevationGainM: Double = 0.0,
    val elevationLossM: Double = 0.0,
    val energyConsumedKwh: Double = 0.0,
    val regeneratedKwh: Double = 0.0,
    val avgBatteryTemperatureC: Double? = null,
    val avgCabinTemperatureC: Double? = null,
    val consumptionKwh100Km: Double? = null,
    val estimatedCostEur: Double? = null,
    val ecoScore: Int? = null,
)

data class TripPoint(
    val sequence: Int,
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Double,
    val altitudeMeters: Double?,
    val powerKw: Double?,
    val timestamp: Instant,
)

data class Trip(
    val summary: TripSummary,
    val metrics: TripMetrics = TripMetrics(),
    val points: List<TripPoint> = emptyList(),
)

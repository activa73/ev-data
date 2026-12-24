package com.activa73.evdata.service

import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.usecase.CalibrateTripEnergyUseCase
import com.activa73.evdata.domain.usecase.TripCostPricing

internal fun calculateTripConsumption(
    metrics: TripMetrics,
    summary: TripSummary,
    specs: VehicleSpecs?,
    endBatteryPct: Int?,
    calibrationUseCase: CalibrateTripEnergyUseCase,
): Double? {
    val calibration = if (specs != null) {
        calibrationUseCase(
            estimatedEnergyKwh = metrics.energyConsumedKwh,
            distanceKm = metrics.distanceKm,
            startBatteryPct = summary.startBatteryPct,
            endBatteryPct = endBatteryPct,
            specs = specs,
        )
    } else {
        null
    }
    val energyKwh = when {
        calibration == null -> null
        calibration.applied -> calibration.energyKwh
        else -> (metrics.energyConsumedKwh - metrics.regeneratedKwh).coerceAtLeast(0.0)
    }
    return if (metrics.distanceKm > 0 && energyKwh != null) {
        (energyKwh / metrics.distanceKm * 100.0).coerceAtLeast(0.0)
    } else {
        null
    }
}

internal fun calculateTripCost(
    consumption: Double?,
    metrics: TripMetrics,
    pricing: TripCostPricing?,
): Double? {
    if (consumption == null) return null
    val energyKwh = consumption / 100.0 * metrics.distanceKm
    val resolvedPricing = pricing ?: return null
    return resolvedPricing.costForEnergy(energyKwh).coerceAtLeast(0.0)
}

package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.VehicleSpecs
import kotlin.math.abs
import javax.inject.Inject

data class CalibrationResult(
    val energyKwh: Double,
    val correctionFactor: Double,
    val applied: Boolean,
)

/**
 * Calibrage de fin de trajet (§3.C) : n'applique le facteur correctif que si
 * distance >= 5 km ET |delta %| >= 3 %, puis borne le facteur a [0.5 ; 1.8].
 */
class CalibrateTripEnergyUseCase @Inject constructor() {

    operator fun invoke(
        estimatedEnergyKwh: Double,
        distanceKm: Double,
        startBatteryPct: Int?,
        endBatteryPct: Int?,
        specs: VehicleSpecs,
    ): CalibrationResult {
        if (startBatteryPct == null || endBatteryPct == null) {
            return CalibrationResult(estimatedEnergyKwh, 1.0, false)
        }

        val deltaPct = startBatteryPct - endBatteryPct
        if (distanceKm < MIN_DISTANCE_KM ||
            abs(deltaPct) < MIN_DELTA_PCT ||
            estimatedEnergyKwh <= 0.0
        ) {
            return CalibrationResult(estimatedEnergyKwh, 1.0, false)
        }

        val realEnergyKwh = deltaPct / 100.0 * specs.batteryCapacityKwh
        val factor = (realEnergyKwh / estimatedEnergyKwh).coerceIn(MIN_FACTOR, MAX_FACTOR)
        return CalibrationResult(estimatedEnergyKwh * factor, factor, true)
    }

    private companion object {
        const val MIN_DISTANCE_KM = 5.0
        const val MIN_DELTA_PCT = 3
        const val MIN_FACTOR = 0.5
        const val MAX_FACTOR = 1.8
    }
}

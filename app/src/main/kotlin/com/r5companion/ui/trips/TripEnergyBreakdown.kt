package com.r5companion.ui.trips

import com.r5companion.domain.model.Trip

data class TripEnergyBreakdown(
    val netKwh: Double? = null,
    val recoveredKwh: Double? = null,
    val tractionKwh: Double? = null,
    val recoveredSharePct: Double? = null,
)

/**
 * Énergie nette issue de la batterie quand le calibrage est applicable.
 * Sinon, la consommation estimée (modèle) représente l'énergie brute de traction,
 * et l'énergie nette vaut brute − régénération estimée.
 */
fun computeTripEnergyBreakdown(trip: Trip): TripEnergyBreakdown {
    val summary = trip.summary
    val metrics = trip.metrics
    val rawConsumedKwh = metrics.energyConsumedKwh.takeIf { it > 0.0 }
    val deltaPct = if (summary.startBatteryPct != null && summary.endBatteryPct != null) {
        summary.startBatteryPct - summary.endBatteryPct
    } else {
        null
    }
    val recoveredKwh = metrics.regeneratedKwh.takeIf { it > 0.0 }

    val batteryNetKwh = if (
        deltaPct != null &&
        deltaPct >= MIN_DELTA_PCT &&
        metrics.distanceKm >= MIN_DISTANCE_KM &&
        rawConsumedKwh != null
    ) {
        deltaPct / 100.0 * summary.batteryCapacityKwh
    } else {
        null
    }

    if (batteryNetKwh != null) {
        val tractionKwh = if (recoveredKwh != null) {
            batteryNetKwh + recoveredKwh
        } else {
            null
        }
        val recoveredSharePct = if (tractionKwh != null && tractionKwh > 0.0) {
            recoveredKwh?.div(tractionKwh)?.times(100.0)
        } else {
            null
        }
        return TripEnergyBreakdown(
            netKwh = batteryNetKwh,
            recoveredKwh = recoveredKwh,
            tractionKwh = tractionKwh,
            recoveredSharePct = recoveredSharePct,
        )
    }

    val estimatedTractionKwh = rawConsumedKwh ?: metrics.consumptionKwh100Km
        ?.takeIf { metrics.distanceKm > 0.0 }
        ?.let { it.coerceAtLeast(0.0) / 100.0 * metrics.distanceKm }
    val netKwh = estimatedTractionKwh?.let { traction ->
        (traction - (recoveredKwh ?: 0.0)).coerceAtLeast(0.0)
    }
    val recoveredSharePct = if (
        estimatedTractionKwh != null &&
        estimatedTractionKwh > 0.0 &&
        recoveredKwh != null
    ) {
        recoveredKwh / estimatedTractionKwh * 100.0
    } else {
        null
    }

    return TripEnergyBreakdown(
        netKwh = netKwh,
        recoveredKwh = recoveredKwh,
        tractionKwh = estimatedTractionKwh,
        recoveredSharePct = recoveredSharePct,
    )
}

private const val MIN_DISTANCE_KM = 5.0
private const val MIN_DELTA_PCT = 3

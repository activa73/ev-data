package com.r5companion.ui.trips

import com.r5companion.domain.model.Trip

data class TripEnergyBreakdown(
    val netKwh: Double? = null,
    val recoveredKwh: Double? = null,
    val tractionKwh: Double? = null,
    val recoveredSharePct: Double? = null,
)

/**
 * Énergie nette issue de la batterie quand le calibrage est applicable,
 * sinon consommation calibrée × distance / 100, sinon estimation modèle.
 * La régénération reste l'estimation du modèle physique.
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
    val calibratedNetKwh = metrics.consumptionKwh100Km
        ?.takeIf { metrics.distanceKm > 0.0 }
        ?.let { it.coerceAtLeast(0.0) / 100.0 * metrics.distanceKm }
    val modelNetKwh = rawConsumedKwh?.let { consumed ->
        (consumed - metrics.regeneratedKwh).coerceAtLeast(0.0)
    }
    val netKwh = batteryNetKwh ?: calibratedNetKwh ?: modelNetKwh
    val recoveredKwh = metrics.regeneratedKwh.takeIf { it > 0.0 }
    val tractionKwh = if (netKwh != null && recoveredKwh != null) {
        netKwh + recoveredKwh
    } else {
        null
    }
    val recoveredSharePct = if (tractionKwh != null && tractionKwh > 0.0) {
        recoveredKwh?.div(tractionKwh)?.times(100.0)
    } else {
        null
    }

    return TripEnergyBreakdown(
        netKwh = netKwh,
        recoveredKwh = recoveredKwh,
        tractionKwh = tractionKwh,
        recoveredSharePct = recoveredSharePct,
    )
}

private const val MIN_DISTANCE_KM = 5.0
private const val MIN_DELTA_PCT = 3

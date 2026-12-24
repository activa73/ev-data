package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import javax.inject.Inject
import kotlin.math.abs

data class TripEnergy(
    val netKwh: Double? = null,
    val recoveredKwh: Double? = null,
    val grossTractionKwh: Double? = null,
    val consumptionKwh100Km: Double? = null,
    val recoveredSharePct: Double? = null,
    val batteryCalibrated: Boolean = false,
)

/**
 * Source de vérité unique pour l'énergie d'un trajet.
 *
 * - Si le calibrage batterie est applicable, l'énergie nette est celle déjà retenue
 *   pour la consommation enregistrée et le coût.
 * - Sinon, l'énergie nette vaut traction modèle − régénération estimée.
 * - La traction brute vaut nette + récupérée ; la consommation est nette / distance.
 */
class ResolveTripEnergyUseCase @Inject constructor() {
    operator fun invoke(trip: Trip): TripEnergy = resolveTripEnergy(trip)
}

fun resolveTripEnergy(trip: Trip): TripEnergy {
    val summary = trip.summary
    val metrics = trip.metrics
    val distanceKm = metrics.distanceKm.coerceAtLeast(0.0)
    val rawConsumedKwh = metrics.energyConsumedKwh.coerceAtLeast(0.0)
    val recoveredKwh = metrics.regeneratedKwh.takeIf { it > 0.0 }
    val deltaPct = if (summary.startBatteryPct != null && summary.endBatteryPct != null) {
        summary.startBatteryPct - summary.endBatteryPct
    } else {
        null
    }
    val batteryCalibrated = deltaPct != null &&
        abs(deltaPct) >= MIN_DELTA_PCT &&
        distanceKm >= MIN_DISTANCE_KM &&
        rawConsumedKwh > 0.0

    val calibratedNetKwh = if (batteryCalibrated) {
        metrics.consumptionKwh100Km
            ?.takeIf { it.isFinite() && it >= 0.0 }
            ?.let { it / 100.0 * distanceKm }
            ?: deltaPct?.let { delta ->
                val realEnergyKwh = delta / 100.0 * summary.batteryCapacityKwh
                val factor = (realEnergyKwh / rawConsumedKwh).coerceIn(MIN_FACTOR, MAX_FACTOR)
                (rawConsumedKwh * factor).coerceAtLeast(0.0)
            }
    } else {
        null
    }
    val fallbackTractionKwh = metrics.consumptionKwh100Km
        ?.takeIf { metrics.distanceKm > 0.0 && it.isFinite() && it >= 0.0 }
        ?.let { it / 100.0 * metrics.distanceKm }
    val modelTractionKwh = rawConsumedKwh.takeIf { it > 0.0 } ?: fallbackTractionKwh
    val modelNetKwh = modelTractionKwh?.let { traction ->
        (traction - (recoveredKwh ?: 0.0)).coerceAtLeast(0.0)
    }
    val netKwh = calibratedNetKwh ?: modelNetKwh
    val grossTractionKwh = netKwh?.let { it + (recoveredKwh ?: 0.0) }
    val consumptionKwh100Km = if (metrics.distanceKm > 0.0 && netKwh != null) {
        netKwh / metrics.distanceKm * 100.0
    } else {
        null
    }
    val recoveredSharePct = if (
        grossTractionKwh != null &&
        grossTractionKwh > 0.0 &&
        recoveredKwh != null
    ) {
        recoveredKwh / grossTractionKwh * 100.0
    } else {
        null
    }

    return TripEnergy(
        netKwh = netKwh,
        recoveredKwh = recoveredKwh,
        grossTractionKwh = grossTractionKwh,
        consumptionKwh100Km = consumptionKwh100Km,
        recoveredSharePct = recoveredSharePct,
        batteryCalibrated = batteryCalibrated,
    )
}

private const val MIN_DISTANCE_KM = 5.0
private const val MIN_DELTA_PCT = 3
private const val MIN_FACTOR = 0.5
private const val MAX_FACTOR = 1.8

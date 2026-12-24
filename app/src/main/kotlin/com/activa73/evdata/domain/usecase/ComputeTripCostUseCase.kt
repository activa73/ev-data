package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.UserSettings
import javax.inject.Inject
import kotlin.math.min

data class TripCostPricing(
    private val remainingLots: List<CostLot>,
    private val fallbackPrice: Double,
) {
    data class CostLot(
        val remainingKwh: Double,
        val unitPriceEurPerKwh: Double,
    )

    /** Coût de [energyKwh] en consommant les lots du plus récent au plus ancien. */
    fun costForEnergy(energyKwh: Double): Double {
        if (energyKwh <= 0.0) return 0.0
        var remaining = energyKwh
        var cost = 0.0
        for (index in remainingLots.indices.reversed()) {
            if (remaining <= 0.0) break
            val lot = remainingLots[index]
            if (lot.remainingKwh <= 0.0) continue
            val taken = min(remaining, lot.remainingKwh)
            cost += taken * lot.unitPriceEurPerKwh
            remaining -= taken
        }
        if (remaining > 0.0) {
            cost += remaining * fallbackPrice
        }
        return cost.coerceAtLeast(0.0)
    }
}

/**
 * Rejoue l'historique des recharges et trajets avant le trajet courant :
 * chaque recharge connue (énergie + coût) ajoute un lot, chaque trajet précédent
 * consomme les lots du plus récent au plus ancien. Le trajet courant est ensuite
 * valorisé avec le stock restant, puis au prix du dernier lot connu, ou du tarif
 * Standard s'il n'existe aucune recharge connue.
 */
class ComputeTripCostUseCase @Inject constructor() {

    operator fun invoke(
        currentTrip: Trip,
        allTrips: List<Trip>,
        charges: List<Charge>,
        settings: UserSettings,
    ): TripCostPricing {
        val tripStartMs = currentTrip.summary.startTime.toEpochMilliseconds()
        val events = mutableListOf<CostEvent>()
        var lastKnownPrice: Double? = null

        charges.forEach { charge ->
            val endTime = charge.endTime ?: return@forEach
            val energyKwh = charge.energyAddedKwh ?: return@forEach
            val costEur = charge.costEur ?: return@forEach
            if (energyKwh <= 0.0 || costEur < 0.0) return@forEach
            val completedMs = endTime.toEpochMilliseconds()
            if (completedMs > tripStartMs) return@forEach
            events.add(
                CostEvent(
                    timeMs = completedMs,
                    kindOrder = EVENT_CHARGE,
                    energyKwh = energyKwh,
                    unitPriceEurPerKwh = costEur / energyKwh,
                ),
            )
        }

        allTrips.forEach { trip ->
            if (trip.summary.id == currentTrip.summary.id) return@forEach
            if (trip.summary.endTime == null) return@forEach
            val energyKwh = resolveTripEnergy(trip).netKwh ?: 0.0
            if (energyKwh <= 0.0) return@forEach
            val startMs = trip.summary.startTime.toEpochMilliseconds()
            if (startMs > tripStartMs) return@forEach
            events.add(
                CostEvent(
                    timeMs = startMs,
                    kindOrder = EVENT_TRIP,
                    energyKwh = energyKwh,
                    unitPriceEurPerKwh = 0.0,
                ),
            )
        }

        events.sortWith(
            compareBy<CostEvent>(
                { it.timeMs },
                { it.kindOrder },
            ),
        )

        val lots = mutableListOf<TripCostPricing.CostLot>()
        events.forEach { event ->
            if (event.kindOrder == EVENT_CHARGE) {
                lastKnownPrice = event.unitPriceEurPerKwh
                lots.add(
                    TripCostPricing.CostLot(
                        remainingKwh = event.energyKwh,
                        unitPriceEurPerKwh = event.unitPriceEurPerKwh,
                    ),
                )
            } else {
                var remaining = event.energyKwh
                for (index in lots.indices.reversed()) {
                    if (remaining <= 0.0) break
                    val lot = lots[index]
                    val taken = min(remaining, lot.remainingKwh)
                    if (taken > 0.0) {
                        lots[index] = lot.copy(remainingKwh = lot.remainingKwh - taken)
                        remaining -= taken
                    }
                }
            }
        }

        val fallbackPrice = (lastKnownPrice ?: settings.tariffStandardEurPerKwh)
            .coerceAtLeast(0.0)
        return TripCostPricing(
            remainingLots = lots.filter { it.remainingKwh > 0.0 },
            fallbackPrice = fallbackPrice,
        )
    }

    private data class CostEvent(
        val timeMs: Long,
        val kindOrder: Int,
        val energyKwh: Double,
        val unitPriceEurPerKwh: Double,
    )

    private companion object {
        const val EVENT_CHARGE = 0
        const val EVENT_TRIP = 1
    }
}

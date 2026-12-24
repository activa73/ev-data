package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.usecase.resolveTripEnergy

data class TripEnergyBreakdown(
    val netKwh: Double? = null,
    val recoveredKwh: Double? = null,
    val tractionKwh: Double? = null,
    val recoveredSharePct: Double? = null,
)

/** Adapte la source de vérité énergétique commune au bloc d'affichage du détail. */
fun computeTripEnergyBreakdown(trip: Trip): TripEnergyBreakdown {
    val energy = resolveTripEnergy(trip)
    return TripEnergyBreakdown(
        netKwh = energy.netKwh,
        recoveredKwh = energy.recoveredKwh,
        tractionKwh = if (energy.recoveredKwh != null) energy.grossTractionKwh else null,
        recoveredSharePct = energy.recoveredSharePct,
    )
}

package com.r5companion.ui.dashboard

import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.Trip

/** Compte les éléments terminés en attente de synchronisation cloud. */
internal fun countPendingSync(
    trips: List<Trip>,
    charges: List<Charge>,
    source: TelemetrySource = TelemetrySource.KAMEREON,
): Int {
    if (source == TelemetrySource.MOCK) return 0
    val pendingTrips = trips.count { trip ->
        !trip.summary.isSynced && trip.summary.endTime != null
    }
    val pendingCharges = charges.count { charge ->
        !charge.isSynced && charge.endTime != null
    }
    return pendingTrips + pendingCharges
}

internal fun syncBadgeLabel(pendingCount: Int, isSyncing: Boolean = false): String = when {
    isSyncing -> "Synchronisation…"
    pendingCount <= 0 -> "Synchronisé"
    else -> "En attente · $pendingCount"
}

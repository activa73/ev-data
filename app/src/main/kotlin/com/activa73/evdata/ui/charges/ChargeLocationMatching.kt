package com.activa73.evdata.ui.charges

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.util.Geo

/** Indique si deux recharges partagent le même lieu à la marge GPS près. */
internal fun isWithinChargeMargin(
    charge: Charge,
    reference: Charge,
    radiusMeters: Double = ChargingPlaceRepository.MATCH_RADIUS_M,
): Boolean {
    if (charge.id == reference.id) return true
    val lat1 = charge.latitude ?: return false
    val lon1 = charge.longitude ?: return false
    val lat2 = reference.latitude ?: return false
    val lon2 = reference.longitude ?: return false
    return Geo.distanceMeters(lat1, lon1, lat2, lon2) <= radiusMeters
}

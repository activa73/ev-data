package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.ChargingPlace

interface ChargingPlaceRepository {
    /** Réutilise un lieu dans un rayon de 150 m, sinon en crée un avec les coordonnées GPS. */
    suspend fun findOrCreate(
        latitude: Double,
        longitude: Double,
        defaultType: ChargeLocation,
    ): ChargingPlace

    suspend fun updateCategory(id: String, name: String?, locationType: ChargeLocation)

    companion object {
        /** Marge GPS pour reconnaître un même lieu de recharge. */
        const val MATCH_RADIUS_M = 150.0
    }
}

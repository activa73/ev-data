package com.r5companion.domain.repository

import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.ChargingPlace

interface ChargingPlaceRepository {
    /** Réutilise un lieu dans un rayon de 150 m, sinon en crée un avec les coordonnées GPS. */
    suspend fun findOrCreate(
        latitude: Double,
        longitude: Double,
        defaultType: ChargeLocation,
    ): ChargingPlace

    suspend fun rename(id: String, name: String?)

    companion object {
        /** Marge GPS pour reconnaître un même lieu de recharge. */
        const val MATCH_RADIUS_M = 150.0
    }
}

package com.r5companion.domain.repository

import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.ChargingPlace
import kotlinx.coroutines.flow.Flow

interface ChargingPlaceRepository {
    fun observePlaces(): Flow<List<ChargingPlace>>

    /** Réutilise un lieu dans un rayon de 150 m, sinon en crée un avec les coordonnées GPS. */
    suspend fun findOrCreate(
        latitude: Double,
        longitude: Double,
        defaultType: ChargeLocation,
    ): ChargingPlace

    suspend fun rename(id: String, name: String?)
    suspend fun updateType(id: String, locationType: ChargeLocation)

    companion object {
        /** Marge GPS pour reconnaître un même lieu de recharge. */
        const val MATCH_RADIUS_M = 150.0
    }
}

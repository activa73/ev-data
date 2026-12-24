package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.Charge
import kotlinx.coroutines.flow.Flow

interface ChargeRepository {
    fun observeCharges(): Flow<List<Charge>>
    fun observeCharge(id: String): Flow<Charge?>
    suspend fun insertCharge(charge: Charge)
    suspend fun updateCharge(charge: Charge)
    suspend fun findActive(): Charge?
    suspend fun unsyncedCharges(): List<Charge>
    suspend fun markSynced(id: String)
    suspend fun deleteCharge(id: String)
}

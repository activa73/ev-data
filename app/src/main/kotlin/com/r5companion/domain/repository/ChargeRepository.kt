package com.r5companion.domain.repository

import com.r5companion.domain.model.Charge
import kotlinx.coroutines.flow.Flow

interface ChargeRepository {
    fun observeCharges(): Flow<List<Charge>>
    suspend fun insertCharge(charge: Charge)
    suspend fun updateCharge(charge: Charge)
    suspend fun findActive(): Charge?
    suspend fun unsyncedCharges(): List<Charge>
    suspend fun markSynced(id: String)
    suspend fun deleteCharge(id: String)
}

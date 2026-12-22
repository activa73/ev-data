package com.r5companion.data.repository

import com.r5companion.data.local.dao.ChargeDao
import com.r5companion.data.mapper.toDomain
import com.r5companion.data.mapper.toEntity
import com.r5companion.domain.model.Charge
import com.r5companion.domain.repository.ChargeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ChargeRepositoryImpl @Inject constructor(
    private val chargeDao: ChargeDao,
) : ChargeRepository {

    override fun observeCharges(): Flow<List<Charge>> =
        chargeDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun insertCharge(charge: Charge) {
        chargeDao.insert(charge.toEntity())
    }

    override suspend fun updateCharge(charge: Charge) {
        chargeDao.update(charge.toEntity())
    }

    override suspend fun findActive(): Charge? = chargeDao.findActive()?.toDomain()

    override suspend fun unsyncedCharges(): List<Charge> =
        chargeDao.findUnsynced().map { it.toDomain() }

    override suspend fun markSynced(id: String) {
        chargeDao.markSynced(id)
    }

    override suspend fun deleteCharge(id: String) {
        chargeDao.delete(id)
    }
}

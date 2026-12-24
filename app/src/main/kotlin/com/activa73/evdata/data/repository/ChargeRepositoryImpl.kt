package com.activa73.evdata.data.repository

import com.activa73.evdata.data.local.dao.ChargeDao
import com.activa73.evdata.data.mapper.toDomain
import com.activa73.evdata.data.mapper.toEntity
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.repository.ChargeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import javax.inject.Inject

class ChargeRepositoryImpl @Inject constructor(
    private val chargeDao: ChargeDao,
) : ChargeRepository {

    override fun observeCharges(): Flow<List<Charge>> =
        chargeDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeCharge(id: String): Flow<Charge?> =
        chargeDao.observeById(id).map { entity -> entity?.toDomain() }

    override suspend fun insertCharge(charge: Charge) {
        val now = Clock.System.now()
        chargeDao.insert(charge.copy(updatedAt = now, isSynced = false).toEntity())
    }

    override suspend fun updateCharge(charge: Charge) {
        val now = Clock.System.now()
        chargeDao.update(charge.copy(updatedAt = now, isSynced = false).toEntity())
    }

    override suspend fun findActive(): Charge? = chargeDao.findActive()?.toDomain()

    override suspend fun unsyncedCharges(): List<Charge> =
        chargeDao.findUnsynced().map { it.toDomain() }

    override suspend fun markSynced(id: String) {
        chargeDao.markSynced(id)
    }

    override suspend fun deleteCharge(id: String) {
        val now = Clock.System.now()
        chargeDao.softDelete(id = id, deletedAt = now, updatedAt = now)
    }
}

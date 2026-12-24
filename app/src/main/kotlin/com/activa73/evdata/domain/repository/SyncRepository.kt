package com.activa73.evdata.domain.repository

data class SyncStats(val trips: Int, val charges: Int)

interface SyncRepository {
    suspend fun syncUnsynced(): Result<SyncStats>
}

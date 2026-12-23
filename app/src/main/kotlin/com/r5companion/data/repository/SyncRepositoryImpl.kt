package com.r5companion.data.repository

import android.util.Log
import com.r5companion.data.remote.supabase.SupabaseDataSource
import com.r5companion.data.remote.supabase.dto.toChargeDto
import com.r5companion.data.remote.supabase.dto.toRouteDto
import com.r5companion.data.remote.supabase.dto.toTripDto
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SyncRepository
import com.r5companion.domain.repository.SyncStats
import com.r5companion.domain.repository.TripRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** Offline-first : on n'écrase isSynced qu'après acknowledgement du cloud. */
class SyncRepositoryImpl @Inject constructor(
    private val dataSource: SupabaseDataSource,
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
) : SyncRepository {

    private val syncMutex = Mutex()

    override suspend fun syncUnsynced(): Result<SyncStats> = syncMutex.withLock {
        runCatching {
        val trips = tripRepository.unsyncedTrips()
        val charges = chargeRepository.unsyncedCharges()
        if (trips.isEmpty() && charges.isEmpty()) {
            return@runCatching SyncStats(0, 0)
        }

        val userId = dataSource.ensureSignedIn()

        if (trips.isNotEmpty()) {
            dataSource.upsertTrips(trips.map { it.toTripDto(userId) })
            dataSource.upsertRoutes(trips.map { it.toRouteDto(userId) })
            trips.forEach { tripRepository.markSynced(it.summary.id) }
        }
        if (charges.isNotEmpty()) {
            dataSource.upsertCharges(charges.map { it.toChargeDto(userId) })
            charges.forEach { chargeRepository.markSynced(it.id) }
        }

        SyncStats(trips.size, charges.size)
        }.onFailure { error ->
            Log.w(TAG, "Synchronisation échouée : ${error::class.simpleName}: ${error.message}", error)
        }
    }

    private companion object {
        const val TAG = "SupabaseSync"
    }
}

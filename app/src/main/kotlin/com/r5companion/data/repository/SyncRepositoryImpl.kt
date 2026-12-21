package com.r5companion.data.repository

import com.r5companion.BuildConfig
import com.r5companion.data.remote.supabase.SupabaseDataSource
import com.r5companion.data.remote.supabase.dto.toChargeDto
import com.r5companion.data.remote.supabase.dto.toRouteDto
import com.r5companion.data.remote.supabase.dto.toTripDto
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SyncRepository
import com.r5companion.domain.repository.SyncStats
import com.r5companion.domain.repository.TripRepository
import javax.inject.Inject

/** Offline-first : on n'écrase isSynced qu'après acknowledgement du cloud. */
class SyncRepositoryImpl @Inject constructor(
    private val dataSource: SupabaseDataSource,
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
) : SyncRepository {

    override suspend fun syncUnsynced(): Result<SyncStats> = runCatching {
        dataSource.signIn()
        val userId = BuildConfig.SUPABASE_USER_ID
        val trips = tripRepository.unsyncedTrips()
        val charges = chargeRepository.unsyncedCharges()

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
    }
}

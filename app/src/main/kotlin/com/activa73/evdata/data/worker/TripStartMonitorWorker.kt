package com.activa73.evdata.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.activa73.evdata.domain.repository.TripAutoDetectionController
import com.activa73.evdata.domain.repository.TripRepository
import kotlinx.coroutines.CancellationException

/** Évalue périodiquement la télémétrie après connexion Bluetooth, pendant une durée bornée. */
class TripStartMonitorWorker(
    context: Context,
    params: WorkerParameters,
    private val autoDetectionController: TripAutoDetectionController,
    private val tripRepository: TripRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val startedAtMs = inputData.getLong(
            TripStartMonitorScheduling.KEY_STARTED_AT_MS,
            0L,
        ).takeIf { it > 0L } ?: System.currentTimeMillis()
        return try {
            val decision = autoDetectionController.evaluateCurrent()
            val hasActiveTrip = runCatching { tripRepository.findActiveTrip() != null }
                .getOrDefault(false)
            if (shouldContinueTripStartMonitoring(
                    startedAtMs = startedAtMs,
                    nowMs = System.currentTimeMillis(),
                    decision = decision,
                    hasActiveTrip = hasActiveTrip,
                )
            ) {
                TripStartMonitorScheduling.scheduleNext(applicationContext, startedAtMs)
            }
            Result.success()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.retry()
        }
    }
}

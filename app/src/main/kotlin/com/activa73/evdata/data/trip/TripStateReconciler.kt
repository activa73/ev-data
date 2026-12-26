package com.activa73.evdata.data.trip

import android.content.Context
import android.util.Log
import com.activa73.evdata.data.datastore.TripDetectionStore
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.data.worker.TripPostStopRefreshWorker
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.service.TripRecordingSession
import com.activa73.evdata.ui.widget.WidgetUpdateScheduling
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Répare au démarrage les incohérences entre la base Room, le service
 * d'enregistrement et le drapeau « enregistrement automatique actif ».
 */
@Singleton
class TripStateReconciler @Inject constructor(
    private val tripRepository: TripRepository,
    private val detectionStore: TripDetectionStore,
    private val recordingSession: TripRecordingSession,
    @ApplicationContext private val appContext: Context,
) {

    private val mutex = Mutex()

    suspend fun reconcile() {
        mutex.withLock {
            val activeTrip = runCatching { tripRepository.findActiveTrip() }.getOrNull()
            if (activeTrip == null) {
                clearAutoFlagIfNeeded()
                return@withLock
            }
            if (recordingSession.isServiceRecording) return@withLock

            val tripId = activeTrip.summary.id
            if (activeTrip.points.isEmpty()) {
                Log.d(TAG, "Trajet actif vide orphelin supprimé id=$tripId")
                tripRepository.discardEmptyActiveTrip(tripId)
            } else {
                val lastPointAt = activeTrip.points.maxOfOrNull { it.timestamp }
                val endTime = listOfNotNull(
                    lastPointAt,
                    activeTrip.summary.startTime,
                ).maxOrNull() ?: Clock.System.now()
                Log.d(TAG, "Trajet actif orphelin finalisé id=$tripId endTime=$endTime")
                tripRepository.updateTrip(
                    activeTrip.copy(
                        summary = activeTrip.summary.copy(endTime = endTime),
                    ),
                )
                TripPostStopRefreshWorker.schedule(appContext, tripId)
            }
            detectionStore.setAutoRecordingActive(false)
            WidgetUpdateScheduling.requestUpdate(appContext)
            runCatching { SyncScheduling.requestImmediate(appContext) }
        }
    }

    private suspend fun clearAutoFlagIfNeeded() {
        if (runCatching { detectionStore.isAutoRecordingActive() }.getOrDefault(false)) {
            detectionStore.setAutoRecordingActive(false)
        }
    }

    private companion object {
        const val TAG = "TripStateReconciler"
    }
}

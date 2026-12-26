package com.activa73.evdata.ui.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.activa73.evdata.data.widget.WidgetSnapshotStore
import com.activa73.evdata.domain.repository.TripRepository

class WidgetUpdateWorker(
    context: Context,
    params: WorkerParameters,
    private val snapshotStore: WidgetSnapshotStore,
    private val tripRepository: TripRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val snapshot = snapshotStore.read()
        val tripActive = runCatching { tripRepository.findActiveTrip() != null }
            .getOrDefault(false)
        EvDataWidgetProvider.updateAllWidgets(applicationContext, snapshot, tripActive)
        return Result.success()
    }
}

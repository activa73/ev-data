package com.activa73.evdata.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** Chaîne de contrôles rapprochés après connexion Bluetooth pour détecter un démarrage de trajet. */
internal object TripStartMonitorScheduling {
    private const val UNIQUE_NAME = "trip_start_monitor"
    const val KEY_STARTED_AT_MS = "monitor_started_at_ms"

    fun start(context: Context) {
        val startedAtMs = System.currentTimeMillis()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_NAME,
            ExistingWorkPolicy.REPLACE,
            buildRequest(startedAtMs, TRIP_START_MONITOR_FIRST_DELAY_SECONDS),
        )
    }

    fun scheduleNext(context: Context, startedAtMs: Long) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            buildRequest(startedAtMs, TRIP_START_MONITOR_INTERVAL_SECONDS),
        )
    }

    fun stop(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
    }

    private fun buildRequest(startedAtMs: Long, delaySeconds: Long): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<TripStartMonitorWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(workDataOf(KEY_STARTED_AT_MS to startedAtMs))
            .build()
}

package com.activa73.evdata.data.worker

import android.content.Context
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Déclenche une synchro immédiate en arrière-plan après une fin de trajet ou de recharge. */
internal object SyncScheduling {
    private const val UNIQUE_NAME = "supabase_sync_now"
    private const val INITIAL_DELAY_SECONDS = 2L
    private const val FOREGROUND_THROTTLE_MS = 30_000L

    @Volatile
    private var lastForegroundRequestMs = 0L

    /** Synchro au démarrage / retour au premier plan, limitée à une demande toutes les 30 s. */
    fun requestOnForeground(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastForegroundRequestMs < FOREGROUND_THROTTLE_MS) return
        lastForegroundRequestMs = now
        requestImmediate(context)
    }

    fun requestImmediate(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInitialDelay(INITIAL_DELAY_SECONDS, TimeUnit.SECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }
}

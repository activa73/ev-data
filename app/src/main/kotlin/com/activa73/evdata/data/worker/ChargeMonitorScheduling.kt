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

/** Chaîne de surveillances rapprochées tant qu'une recharge est en cours. */
internal object ChargeMonitorScheduling {
    const val KEY_MONITOR_CHARGE_ID = "monitor_charge_id"
    const val MONITOR_INTERVAL_SECONDS = 60L

    /** Crée la chaîne seulement si aucune surveillance n'existe déjà pour cette recharge. */
    fun ensureScheduled(context: Context, chargeId: String) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(chargeId),
            ExistingWorkPolicy.KEEP,
            buildRequest(chargeId),
        )
    }

    /** Ajoute le prochain contrôle à la suite de la surveillance courante. */
    fun scheduleNext(context: Context, chargeId: String) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(chargeId),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            buildRequest(chargeId),
        )
    }

    private fun buildRequest(chargeId: String): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<ChargeDetectionWorker>()
            .setInitialDelay(MONITOR_INTERVAL_SECONDS, TimeUnit.SECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(workDataOf(KEY_MONITOR_CHARGE_ID to chargeId))
            .build()

    private fun uniqueName(chargeId: String) = "charge_monitor_$chargeId"
}

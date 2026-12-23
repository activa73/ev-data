package com.r5companion.data.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.repository.ChargeRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Force une détection immédiate quand un snapshot montre un début ou une fin de charge. */
@Singleton
class ChargeDetectionScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chargeRepository: ChargeRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun onSnapshot(snapshot: TelemetrySnapshot) {
        if (snapshot.chargingStatus == ChargingStatus.UNKNOWN) return
        val charging = snapshot.chargingStatus == ChargingStatus.CHARGING
        scope.launch {
            val active = runCatching { chargeRepository.findActive() != null }.getOrDefault(false)
            val needsDetection = (charging && !active) || (!charging && active)
            if (!needsDetection) return@launch
            val request = OneTimeWorkRequestBuilder<ChargeDetectionWorker>().build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request,
                )
            }
        }
    }

    private companion object {
        const val UNIQUE_WORK_NAME = "charge_detection_immediate"
    }
}

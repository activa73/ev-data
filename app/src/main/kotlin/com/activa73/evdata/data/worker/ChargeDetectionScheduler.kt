package com.activa73.evdata.data.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.ChargeSampleRepository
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
    private val chargeSampleRepository: ChargeSampleRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun onSnapshot(snapshot: TelemetrySnapshot) {
        if (snapshot.source == TelemetrySource.MOCK) return
        if (snapshot.chargingStatus == ChargingStatus.UNKNOWN) return
        val charging = snapshot.chargingStatus == ChargingStatus.CHARGING
        scope.launch {
            val activeCharge = runCatching { chargeRepository.findActive() }.getOrNull()
            val active = activeCharge != null
            val needsDetection = (charging && !active) || (!charging && active)
            if (needsDetection) {
                val request = OneTimeWorkRequestBuilder<ChargeDetectionWorker>().build()
                runCatching {
                    WorkManager.getInstance(context).enqueueUniqueWork(
                        UNIQUE_WORK_NAME,
                        ExistingWorkPolicy.KEEP,
                        request,
                    )
                }
            } else if (charging && activeCharge != null) {
                runCatching {
                    chargeSampleRepository.recordPoint(
                        chargeId = activeCharge.id,
                        timestamp = snapshot.timestamp,
                        batteryPct = snapshot.batteryPct,
                        powerKw = snapshot.chargingPowerKw,
                        minIntervalMillis = SAMPLE_MIN_INTERVAL_MS,
                    )
                }
                runCatching {
                    ChargeMonitorScheduling.ensureScheduled(context, activeCharge.id)
                }
            }
        }
    }

    private companion object {
        const val UNIQUE_WORK_NAME = "charge_detection_immediate"
        const val SAMPLE_MIN_INTERVAL_MS = 45_000L
    }
}

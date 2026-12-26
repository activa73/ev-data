package com.activa73.evdata.data.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.CalibrateTripEnergyUseCase
import com.activa73.evdata.domain.usecase.ComputeTripCostUseCase
import kotlinx.coroutines.flow.first

/** Relance une lecture Kamereon après l'arrêt d'un trajet pour récupérer batterie/odomètre finaux. */
class TripPostStopRefreshWorker(
    context: Context,
    params: WorkerParameters,
    private val telemetryRepository: TelemetryRepository,
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
    private val settingsRepository: SettingsRepository,
    private val calibrationUseCase: CalibrateTripEnergyUseCase,
    private val computeTripCostUseCase: ComputeTripCostUseCase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val tripId = inputData.getString(KEY_TRIP_ID) ?: return Result.success()
        val trip = tripRepository.findTrip(tripId) ?: return Result.success()
        val snapshot = runCatching { telemetryRepository.snapshot() }.getOrNull()
            ?: return Result.retry()
        val endBattery = snapshot.batteryPct
        val odometerKm = snapshot.odometerKm
        Log.d(
            TAG,
            "refresh trip=$tripId battery=${endBattery?.let { "$it%" } ?: "-"} " +
                "odometerKm=${odometerKm?.let { "%.1f".format(it) } ?: "-"} " +
                "batteryUpdatedAt=${snapshot.details?.battery?.updatedAt ?: "-"} " +
                "cockpitUpdatedAt=${snapshot.details?.cockpitUpdatedAt ?: "-"}",
        )

        if (endBattery != null && endBattery != trip.summary.endBatteryPct) {
            val latest = tripRepository.findTrip(tripId) ?: return Result.success()
            if (latest.summary.updatedAt != trip.summary.updatedAt) return Result.success()
            val specs = runCatching { settingsRepository.activeProfile() }.getOrNull()
            val metrics = trip.metrics
            val calibration = specs?.let {
                calibrationUseCase(
                    estimatedEnergyKwh = metrics.energyConsumedKwh,
                    distanceKm = metrics.distanceKm,
                    startBatteryPct = trip.summary.startBatteryPct,
                    endBatteryPct = endBattery,
                    specs = it,
                )
            }
            val energyKwh = when {
                calibration == null -> null
                calibration.applied -> calibration.energyKwh
                else -> (metrics.energyConsumedKwh - metrics.regeneratedKwh).coerceAtLeast(0.0)
            }
            val consumption = if (metrics.distanceKm > 0 && energyKwh != null) {
                (energyKwh / metrics.distanceKm * 100.0).coerceAtLeast(0.0)
            } else {
                metrics.consumptionKwh100Km
            }
            val updatedTrip = trip.copy(
                summary = trip.summary.copy(
                    endBatteryPct = endBattery,
                    isSynced = false,
                ),
                metrics = metrics.copy(
                    consumptionKwh100Km = consumption,
                    estimatedCostEur = metrics.estimatedCostEur,
                ),
            )
            val cost = if (consumption != null) {
                val settings = settingsRepository.settings.first()
                val pricing = computeTripCostUseCase(
                    currentTrip = updatedTrip,
                    allTrips = runCatching { tripRepository.observeTrips().first() }
                        .getOrDefault(emptyList()),
                    charges = runCatching { chargeRepository.observeCharges().first() }
                        .getOrDefault(emptyList()),
                    settings = settings,
                )
                pricing.costForEnergy(consumption / 100.0 * metrics.distanceKm)
                    .coerceAtLeast(0.0)
            } else {
                metrics.estimatedCostEur
            }
            tripRepository.updateTrip(
                updatedTrip.copy(
                    metrics = updatedTrip.metrics.copy(estimatedCostEur = cost),
                ),
            )
            runCatching { SyncScheduling.requestImmediate(applicationContext) }
        }
        return Result.success()
    }

    companion object {
        const val KEY_TRIP_ID = "trip_id"
        private const val TAG = "TripPostStopRefresh"
        private const val POST_STOP_REFRESH_1_S = 60L
        private const val POST_STOP_REFRESH_2_S = 180L

        fun schedule(context: Context, tripId: String) {
            val workManager = WorkManager.getInstance(context)
            listOf(POST_STOP_REFRESH_1_S, POST_STOP_REFRESH_2_S).forEach { delaySec ->
                val request = OneTimeWorkRequestBuilder<TripPostStopRefreshWorker>()
                    .setInitialDelay(delaySec, TimeUnit.SECONDS)
                    .setInputData(workDataOf(KEY_TRIP_ID to tripId))
                    .build()
                workManager.enqueueUniqueWork(
                    "trip_post_stop_refresh_${tripId}_$delaySec",
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }
    }
}

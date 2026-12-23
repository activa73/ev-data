package com.r5companion.data.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.r5companion.domain.model.electricityTariffAt
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.TripRepository
import com.r5companion.domain.usecase.CalibrateTripEnergyUseCase
import kotlinx.coroutines.flow.first

/** Relance une lecture Kamereon après l'arrêt d'un trajet pour récupérer batterie/odomètre finaux. */
class TripPostStopRefreshWorker(
    context: Context,
    params: WorkerParameters,
    private val telemetryRepository: TelemetryRepository,
    private val tripRepository: TripRepository,
    private val settingsRepository: SettingsRepository,
    private val calibrationUseCase: CalibrateTripEnergyUseCase,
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
            val consumption = if (metrics.distanceKm > 0 && calibration != null) {
                (calibration.energyKwh / metrics.distanceKm * 100.0).coerceAtLeast(0.0)
            } else {
                metrics.consumptionKwh100Km
            }
            val tariff = runCatching {
                settingsRepository.settings.first().electricityTariffAt(trip.summary.startTime)
            }.getOrDefault(DEFAULT_TARIFF_EUR_PER_KWH)
            val cost = if (consumption != null) {
                (consumption / 100.0 * metrics.distanceKm * tariff).coerceAtLeast(0.0)
            } else {
                metrics.estimatedCostEur
            }
            tripRepository.updateTrip(
                trip.copy(
                    summary = trip.summary.copy(
                        endBatteryPct = endBattery,
                        isSynced = false,
                    ),
                    metrics = metrics.copy(
                        consumptionKwh100Km = consumption,
                        estimatedCostEur = cost,
                    ),
                ),
            )
        }
        return Result.success()
    }

    companion object {
        const val KEY_TRIP_ID = "trip_id"
        private const val TAG = "TripPostStopRefresh"
        private const val DEFAULT_TARIFF_EUR_PER_KWH = 0.27
    }
}

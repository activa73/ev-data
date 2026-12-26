package com.activa73.evdata.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.isHomeCharge
import com.activa73.evdata.data.notifications.SmartNotificationManager
import com.activa73.evdata.data.repository.ChargeCategoryPolicy
import com.activa73.evdata.data.repository.ChargeCategoryResolver
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.ChargeSampleRepository
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.usecase.ComputeChargeCostUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Détecte passage en charge / fin de charge et enregistre localement (isSynced = false). */
class ChargeDetectionWorker(
    context: Context,
    params: WorkerParameters,
    private val telemetryRepository: TelemetryRepository,
    private val settingsRepository: SettingsRepository,
    private val chargeRepository: ChargeRepository,
    private val chargingPlaceRepository: ChargingPlaceRepository,
    private val costUseCase: ComputeChargeCostUseCase,
    private val detectionLock: ChargeDetectionLock,
    private val categoryResolver: ChargeCategoryResolver,
    private val sampleRepository: ChargeSampleRepository,
    private val smartNotificationManager: SmartNotificationManager,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): androidx.work.ListenableWorker.Result =
        detectionLock.mutex.withLock {
            detectionWork()
        }

    private suspend fun detectionWork(): androidx.work.ListenableWorker.Result {
        return try {
            val monitorChargeId = inputData.getString(ChargeMonitorScheduling.KEY_MONITOR_CHARGE_ID)
            val settings = settingsRepository.settings.first()
            val needsFreshLocation = monitorChargeId == null &&
                settings.notifyPlugReminder &&
                settings.homeLatitude != null &&
                settings.homeLongitude != null
            val telemetry = telemetryRepository.snapshot(
                triggerChargeDetection = false,
                mode = if (needsFreshLocation) {
                    TelemetryFetchMode.LIGHTWEIGHT
                } else {
                    TelemetryFetchMode.BATTERY_ONLY
                },
            )
            // Mode démo local : aucune création/finalisation automatique de recharge.
            if (telemetry.source == TelemetrySource.MOCK) {
                return androidx.work.ListenableWorker.Result.success()
            }
            val active = chargeRepository.findActive()
            val action = decideChargeDetection(telemetry.chargingStatus, active != null)

        when (action) {
            ChargeDetectionAction.START -> {
                val specs = settings.activeProfile
                val latitude = telemetry.latitude
                val longitude = telemetry.longitude
                val resolvedCategory = if (latitude != null && longitude != null) {
                    categoryResolver.resolve(latitude, longitude)
                } else {
                    null
                }
                val place = if (latitude != null && longitude != null) {
                    chargingPlaceRepository.findOrCreate(
                        latitude = latitude,
                        longitude = longitude,
                        defaultType = resolvedCategory?.locationType ?: ChargeLocation.EXTERIEUR,
                    ).let { existing ->
                        val targetType = resolvedCategory?.locationType
                        val targetName = resolvedCategory?.locationName
                        if (targetType != null &&
                            (existing.locationType != targetType || existing.name != targetName)
                        ) {
                            chargingPlaceRepository.updateCategory(
                                id = existing.id,
                                name = targetName,
                                locationType = targetType,
                            )
                            existing.copy(locationType = targetType, name = targetName)
                        } else {
                            existing
                        }
                    }
                } else {
                    null
                }
                val startTime = telemetry.details?.battery?.chargingStatusUpdatedAt
                    ?: telemetry.timestamp
                val chargeId = UUID.randomUUID().toString()
                chargeRepository.insertCharge(
                    Charge(
                        id = chargeId,
                        vehicleProfileId = specs.id,
                        vehicleProfileName = specs.name,
                        batteryCapacityKwh = specs.batteryCapacityKwh,
                        startTime = startTime,
                        locationType = resolvedCategory?.locationType
                            ?: place?.locationType
                            ?: ChargeLocation.EXTERIEUR,
                        locationName = resolvedCategory?.locationName
                            ?: ChargeCategoryPolicy.meaningfulName(place?.name),
                        latitude = latitude,
                        longitude = longitude,
                        startBatteryPct = telemetry.batteryPct,
                        isSynced = false,
                        driverLabel = settings.driverName.trim().takeIf { it.isNotEmpty() },
                    ),
                )
                sampleRepository.recordPoint(
                    chargeId = chargeId,
                    timestamp = startTime,
                    batteryPct = telemetry.batteryPct,
                    powerKw = telemetry.chargingPowerKw,
                )
                if (telemetry.timestamp.toEpochMilliseconds() -
                    startTime.toEpochMilliseconds() >= 60_000L
                ) {
                    sampleRepository.recordPoint(
                        chargeId = chargeId,
                        timestamp = telemetry.timestamp,
                        batteryPct = telemetry.batteryPct,
                        powerKw = telemetry.chargingPowerKw,
                    )
                }
                scheduleNextMonitor(chargeId, fromChain = monitorChargeId == chargeId)
                smartNotificationManager.onChargingSnapshot(chargeId, telemetry, settings)
                SyncScheduling.requestImmediate(applicationContext)
            }

            ChargeDetectionAction.FINALIZE -> {
                if (active != null) {
                    val addedKwh = if (active.startBatteryPct != null && telemetry.batteryPct != null) {
                        ((telemetry.batteryPct - active.startBatteryPct) / 100.0 *
                            active.batteryCapacityKwh).coerceAtLeast(0.0)
                    } else {
                        0.0
                    }
                    val endTime = telemetry.details?.battery?.chargingStatusUpdatedAt
                        ?.takeIf { it >= active.startTime }
                        ?: telemetry.timestamp
                    val durationMs = (endTime.toEpochMilliseconds() -
                        active.startTime.toEpochMilliseconds()).coerceAtLeast(0L)
                    val averagePowerKw = if (durationMs > 0L && addedKwh > 0.0) {
                        addedKwh / (durationMs / 3_600_000.0)
                    } else {
                        telemetry.chargingPowerKw
                    }
                    val cost = if (active.costEur == null && active.isHomeCharge()) {
                        costUseCase(addedKwh, active.startTime, endTime, settings)
                    } else {
                        active.costEur
                    }
                    chargeRepository.updateCharge(
                        active.copy(
                            endTime = endTime,
                            endBatteryPct = telemetry.batteryPct,
                            energyAddedKwh = addedKwh,
                            avgPowerKw = averagePowerKw,
                            costEur = cost,
                        ),
                    )
                    sampleRepository.recordPoint(
                        chargeId = active.id,
                        timestamp = endTime,
                        batteryPct = telemetry.batteryPct,
                        powerKw = telemetry.chargingPowerKw,
                    )
                    smartNotificationManager.onChargeFinished(active.id, telemetry, settings)
                    SyncScheduling.requestImmediate(applicationContext)
                }
            }

            ChargeDetectionAction.CONTINUE,
            ChargeDetectionAction.RETRY,
            -> {
                if (active != null) {
                    sampleRepository.recordPoint(
                        chargeId = active.id,
                        timestamp = telemetry.timestamp,
                        batteryPct = telemetry.batteryPct,
                        powerKw = telemetry.chargingPowerKw,
                        minIntervalMillis = SAMPLE_MIN_INTERVAL_MS,
                    )
                    scheduleNextMonitor(active.id, fromChain = monitorChargeId == active.id)
                    smartNotificationManager.onChargingSnapshot(active.id, telemetry, settings)
                }
            }

            ChargeDetectionAction.NONE -> Unit
        }
        androidx.work.ListenableWorker.Result.success()
    } catch (exception: Exception) {
        androidx.work.ListenableWorker.Result.retry()
    }
    }

    private fun scheduleNextMonitor(chargeId: String, fromChain: Boolean) {
        runCatching {
            if (fromChain) {
                ChargeMonitorScheduling.scheduleNext(applicationContext, chargeId)
            } else {
                ChargeMonitorScheduling.ensureScheduled(applicationContext, chargeId)
            }
        }
    }

    private companion object {
        const val SAMPLE_MIN_INTERVAL_MS = 45_000L
    }
}

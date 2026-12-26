package com.activa73.evdata.data.worker

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.activa73.evdata.data.notifications.SmartNotificationManager
import com.activa73.evdata.data.repository.ChargeCategoryResolver
import com.activa73.evdata.data.widget.WidgetSnapshotStore
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.ChargeSampleRepository
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.repository.TripAutoDetectionController
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.CalibrateTripEnergyUseCase
import com.activa73.evdata.domain.usecase.ComputeChargeCostUseCase
import com.activa73.evdata.domain.usecase.ComputeTripCostUseCase
import com.activa73.evdata.ui.widget.WidgetRefreshWorker
import com.activa73.evdata.ui.widget.WidgetUpdateWorker
import javax.inject.Inject

/** Factory explicite : évite l'annotation assistée tout en gardant l'injection Hilt. */
class R5WorkerFactory @Inject constructor(
    private val syncRepository: SyncRepository,
    private val telemetryRepository: TelemetryRepository,
    private val settingsRepository: SettingsRepository,
    private val chargeRepository: ChargeRepository,
    private val chargingPlaceRepository: ChargingPlaceRepository,
    private val costUseCase: ComputeChargeCostUseCase,
    private val autoDetectionController: TripAutoDetectionController,
    private val tripRepository: TripRepository,
    private val calibrationUseCase: CalibrateTripEnergyUseCase,
    private val computeTripCostUseCase: ComputeTripCostUseCase,
    private val chargeDetectionLock: ChargeDetectionLock,
    private val chargeCategoryResolver: ChargeCategoryResolver,
    private val chargeSampleRepository: ChargeSampleRepository,
    private val widgetSnapshotStore: WidgetSnapshotStore,
    private val smartNotificationManager: SmartNotificationManager,
) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        SyncWorker::class.java.name ->
            SyncWorker(appContext, workerParameters, syncRepository)

        ChargeDetectionWorker::class.java.name ->
            ChargeDetectionWorker(
                appContext,
                workerParameters,
                telemetryRepository,
                settingsRepository,
                chargeRepository,
                chargingPlaceRepository,
                costUseCase,
                chargeDetectionLock,
                chargeCategoryResolver,
                chargeSampleRepository,
                smartNotificationManager,
            )

        TripAutoDetectionWorker::class.java.name ->
            TripAutoDetectionWorker(appContext, workerParameters, autoDetectionController)

        TripStartMonitorWorker::class.java.name ->
            TripStartMonitorWorker(
                appContext,
                workerParameters,
                autoDetectionController,
                tripRepository,
            )

        TripPostStopRefreshWorker::class.java.name ->
            TripPostStopRefreshWorker(
                appContext,
                workerParameters,
                telemetryRepository,
                tripRepository,
                chargeRepository,
                settingsRepository,
                calibrationUseCase,
                computeTripCostUseCase,
            )

        WidgetUpdateWorker::class.java.name ->
            WidgetUpdateWorker(
                appContext,
                workerParameters,
                widgetSnapshotStore,
                tripRepository,
            )

        WidgetRefreshWorker::class.java.name ->
            WidgetRefreshWorker(
                appContext,
                workerParameters,
                telemetryRepository,
            )

        else -> null
    }
}

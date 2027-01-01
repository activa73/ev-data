package com.activa73.evdata.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.activa73.evdata.data.datastore.TripDetectionStore
import com.activa73.evdata.data.trip.TripStateReconciler
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.data.worker.TripPostStopRefreshWorker
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripAutoStartFailureReason
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.model.hasMeasurement
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.CalibrateTripEnergyUseCase
import com.activa73.evdata.domain.usecase.ComputeEnergyUseCase
import com.activa73.evdata.domain.usecase.ComputeTripCostUseCase
import com.activa73.evdata.domain.usecase.MotionSample
import com.activa73.evdata.domain.usecase.TripCostPricing
import com.activa73.evdata.ui.widget.WidgetUpdateScheduling
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@AndroidEntryPoint
class TripRecordingService : Service() {

    @Inject lateinit var tripRepository: TripRepository
    @Inject lateinit var chargeRepository: ChargeRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var telemetryRepository: TelemetryRepository
    @Inject lateinit var energyUseCase: ComputeEnergyUseCase
    @Inject lateinit var calibrationUseCase: CalibrateTripEnergyUseCase
    @Inject lateinit var computeTripCostUseCase: ComputeTripCostUseCase
    @Inject lateinit var detectionStore: TripDetectionStore
    @Inject lateinit var recordingSession: TripRecordingSession
    @Inject lateinit var stateReconciler: TripStateReconciler

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothMonitor by lazy {
        TripBluetoothLinkMonitor(
            context = this,
            onDisconnected = ::onVehicleBluetoothDisconnected,
            onReconnected = ::onVehicleBluetoothReconnected,
        )
    }
    private val locationManager: LocationManager by lazy {
        getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val nowMs = System.currentTimeMillis()
            val previousLat = lastFixLatitude
            val previousLon = lastFixLongitude
            val movedMeters = if (previousLat != null && previousLon != null) {
                distanceMeters(previousLat, previousLon, location.latitude, location.longitude)
            } else {
                0.0
            }
            val elapsedMs = if (lastFixTimestampMs > 0L) nowMs - lastFixTimestampMs else 0L
            lastFixLatitude = location.latitude
            lastFixLongitude = location.longitude
            lastFixTimestampMs = nowMs

            val assessment = assessTripMovement(
                hasSpeed = location.hasSpeed(),
                speedMs = location.speed,
                movedMeters = movedMeters,
                elapsedMs = elapsedMs,
            )
            val bluetoothConnected = bluetoothMonitor.isConnected
            val decision = decideTraceRecording(
                autoStarted = autoStarted,
                gps = assessment,
                vehicleBluetoothConnected = bluetoothConnected,
            )
            if (lastLoggedTraceActive != decision.recordTrace) {
                lastLoggedTraceActive = decision.recordTrace
                Log.d(
                    TAG,
                    "Trace GPS=${decision.recordTrace} vitesse=${"%.1f".format(assessment.speedKmh)} km/h " +
                        "gpsMoving=${assessment.moving} bluetooth=$bluetoothConnected auto=$autoStarted",
                )
            }
            if (!decision.recordTrace) {
                if (autoStarted) {
                    lastPoint = null
                    lastSampleMs = 0L
                    maybeFinalizeIfIdle(nowMs, "immobilité GPS")
                }
                return
            }

            lastMoveMs = nowMs
            if (previousLat != null && previousLon != null) {
                distanceM += movedMeters
            }
            if (!shouldSampleLocation(nowMs, lastSampleMs)) return
            lastSampleMs = nowMs
            scope.launch { recordPoint(location, assessment.speedKmh, nowMs) }
        }

        override fun onProviderDisabled(provider: String) = Unit
        override fun onProviderEnabled(provider: String) = Unit
    }

    private var summary: TripSummary? = null
    private var profile: VehicleSpecs? = null
    @Volatile
    private var lastPoint: TripPoint? = null
    private var sequence = 0
    private var distanceM = 0.0
    private var maxSpeedKmh = 0.0
    private var elevationGainM = 0.0
    private var elevationLossM = 0.0
    private var consumedEnergyJ = 0.0
    private var recoveredEnergyJ = 0.0
    private val obdAggregator = TripObdAggregator()
    private var batteryTempSumC = 0.0
    private var batteryTempCount = 0
    private var cabinTempSumC = 0.0
    private var cabinTempCount = 0
    private var lastSampleMs = 0L
    @Volatile
    private var lastMoveMs = 0L
    private var idleTimeoutMs = DEFAULT_IDLE_TIMEOUT_MS
    private var lastFixLatitude: Double? = null
    private var lastFixLongitude: Double? = null
    private var lastFixTimestampMs = 0L
    private var autoStarted = false
    private var stopRequested = false
    private var startJob: Job? = null
    private var liveBatteryPct: Int? = null
    private var telemetrySource: TelemetrySource? = null
    private var tripCostPricing: TripCostPricing? = null
    private var batteryObservationJob: Job? = null
    private var idleWatchdogJob: Job? = null
    private var bluetoothDisconnectJob: Job? = null
    private var lastLoggedTraceActive: Boolean? = null
    private val finalizeMutex = Mutex()
    private val tripPersistMutex = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording(intent)
            ACTION_STOP -> scope.launch { finalizeAndStop(reason = "manuel") }
            null -> scope.launch {
                runCatching { stateReconciler.reconcile() }
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startRecording(intent: Intent?) {
        if (summary != null) return
        val isAutoStart = intent?.getBooleanExtra(EXTRA_AUTO_STARTED, false) == true
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            if (isAutoStart) reportAutoStartFailure(TripAutoStartFailureReason.LOCATION_PERMISSION)
            stopSelf()
            return
        }
        createTripNotificationChannel(this)
        val foregroundResult = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildTripNotification(this, "Enregistrement du trajet en cours"),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        }
        if (foregroundResult.isFailure) {
            Log.e(
                TAG,
                "Impossible de démarrer le service de trajet au premier plan",
                foregroundResult.exceptionOrNull(),
            )
            if (isAutoStart) {
                reportAutoStartFailure(TripAutoStartFailureReason.SERVICE_FOREGROUND_REFUSED)
            }
            stopSelf()
            return
        }
        clearTripAutoStartFailureNotification(this)
        scope.launch { detectionStore.clearAutoStartFailure() }
        autoStarted = isAutoStart
        stopRequested = false
        lastFixLatitude = null
        lastFixLongitude = null
        lastFixTimestampMs = 0L
        bluetoothMonitor.vehicleMac = null
        bluetoothMonitor.obdDeviceMac = null
        bluetoothDisconnectJob?.cancel()
        bluetoothDisconnectJob = null
        lastLoggedTraceActive = null
        recordingSession.markStarted()

        startJob = scope.launch {
            detectionStore.setAutoRecordingActive(autoStarted)
            val specs = settingsRepository.activeProfile()
            val settings = settingsRepository.settings.first()
            bluetoothMonitor.vehicleMac = settings.bluetoothMacAddress?.trim()?.takeIf { it.isNotEmpty() }
            bluetoothMonitor.obdDeviceMac = settings.obdDeviceMacAddress?.trim()?.takeIf { it.isNotEmpty() }
            val startSnapshot = readTelemetrySnapshot(preferCache = true)
            obdAggregator.reset()
            obdAggregator.record(startSnapshot)
            val startBattery = startSnapshot?.batteryPct
            liveBatteryPct = startBattery
            val startSource = startSnapshot?.recordableSource()
            telemetrySource = startSource
            val now = Clock.System.now()
            val newSummary = TripSummary(
                id = UUID.randomUUID().toString(),
                vehicleProfileId = specs.id,
                vehicleProfileName = specs.name,
                batteryCapacityKwh = specs.batteryCapacityKwh,
                startTime = now,
                startBatteryPct = startBattery,
                category = "PERSO",
                isSynced = false,
                driverLabel = settings.driverName.trim().takeIf { it.isNotEmpty() },
                telemetrySource = startSource,
            )

            tripCostPricing = runCatching {
                computeTripCostUseCase(
                    currentTrip = Trip(summary = newSummary),
                    allTrips = tripRepository.observeTrips().first(),
                    charges = chargeRepository.observeCharges().first(),
                    settings = settings,
                )
            }.getOrNull()
            profile = specs
            summary = newSummary
            lastPoint = null
            sequence = 0
            distanceM = 0.0
            maxSpeedKmh = 0.0
            elevationGainM = 0.0
            elevationLossM = 0.0
            consumedEnergyJ = 0.0
            recoveredEnergyJ = 0.0
            batteryTempSumC = 0.0
            batteryTempCount = 0
            cabinTempSumC = 0.0
            cabinTempCount = 0
            idleTimeoutMs = settings.idleTimeoutMin * 60_000L
            lastSampleMs = 0L
            lastMoveMs = System.currentTimeMillis()
            tripRepository.closeOpenTrips(now)
            tripRepository.insertTrip(Trip(summary = newSummary))
            WidgetUpdateScheduling.requestUpdate(applicationContext)
            Log.d(TAG, "Trajet démarré id=${newSummary.id} auto=$autoStarted")
            startIdleWatchdog(newSummary.id)
            observeBatteryDuringTrip(newSummary.id)

            withContext(Dispatchers.Main) {
                bluetoothMonitor.register()
                registerLocationListener()
            }
            Log.d(
                TAG,
                "Suivi démarré bluetoothConnecte=${bluetoothMonitor.isConnected} " +
                    "delaiImmobiliteMs=${effectiveIdleTimeoutMs(idleTimeoutMs, bluetoothMonitor.isConnected)}",
            )
            if (stopRequested) finalizeAndStop()
        }
    }

    private fun startIdleWatchdog(tripId: String) {
        idleWatchdogJob?.cancel()
        idleWatchdogJob = scope.launch {
            while (summary?.id == tripId) {
                delay(IDLE_WATCHDOG_INTERVAL_MS)
                if (summary?.id != tripId) break
                maybeFinalizeIfIdle(System.currentTimeMillis(), "immobilité")
            }
        }
    }

    private fun observeBatteryDuringTrip(tripId: String) {
        batteryObservationJob?.cancel()
        batteryObservationJob = scope.launch {
            while (summary?.id == tripId) {
                val snapshot = withTimeoutOrNull(BATTERY_POLL_TIMEOUT_MS) {
                    runCatching { telemetryRepository.snapshot() }.getOrNull()
                }
                if (summary?.id != tripId) break
                snapshot?.recordableSource()?.let { telemetrySource = it }
                obdAggregator.record(snapshot)
                snapshot?.details?.battery?.temperatureC
                    ?.takeIf { it.isFinite() }
                    ?.let { value ->
                        batteryTempSumC += value
                        batteryTempCount++
                    }
                snapshot?.details?.climate?.internalTemperatureC
                    ?.takeIf { it.isFinite() }
                    ?.let { value ->
                        cabinTempSumC += value
                        cabinTempCount++
                    }
                val pct = snapshot?.batteryPct
                if (pct != null && pct != liveBatteryPct) {
                    liveBatteryPct = pct
                    updateLiveTripMetrics()
                }
                delay(ACTIVE_BATTERY_POLL_INTERVAL_MS)
            }
        }
    }

    private fun onVehicleBluetoothDisconnected() {
        if (!autoStarted || summary == null) return
        bluetoothDisconnectJob?.cancel()
        bluetoothDisconnectJob = scope.launch {
            delay(BLUETOOTH_DISCONNECT_CONFIRM_MS)
            if (summary == null) return@launch
            bluetoothDisconnectJob = null
            maybeFinalizeIfIdle(System.currentTimeMillis(), "déconnexion Bluetooth")
        }
    }

    private fun onVehicleBluetoothReconnected() {
        if (!autoStarted) return
        bluetoothDisconnectJob?.cancel()
        bluetoothDisconnectJob = null
    }

    private suspend fun updateLiveTripMetrics() {
        tripPersistMutex.withLock {
            val currentSummary = summary ?: return@withLock
            val specs = profile ?: return@withLock
            val metrics = currentMetrics()
            val consumption = calculateTripConsumption(
                metrics = metrics,
                summary = currentSummary,
                specs = specs,
                endBatteryPct = liveBatteryPct,
                calibrationUseCase = calibrationUseCase,
            )
            val cost = calculateTripCost(consumption, metrics, tripCostPricing)
            tripRepository.updateTrip(
                Trip(
                    summary = currentSummary.copy(
                        telemetrySource = telemetrySource ?: currentSummary.telemetrySource,
                    ),
                    metrics = metrics.copy(
                        consumptionKwh100Km = consumption,
                        estimatedCostEur = cost,
                    ),
                ),
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationListener() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            scope.launch { finalizeAndStop(reason = "permission localisation révoquée") }
            return
        }
        val lastKnown = runCatching {
            locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        }.getOrNull()
        if (lastKnown != null) {
            val ageMs = (SystemClock.elapsedRealtimeNanos() - lastKnown.elapsedRealtimeNanos) /
                1_000_000L
            if (ageMs in 0..INITIAL_LOCATION_MAX_AGE_MS) {
                locationListener.onLocationChanged(lastKnown)
            }
        }
        locationManager.requestLocationUpdates(
            LocationManager.GPS_PROVIDER,
            SAMPLE_INTERVAL_MS,
            0f,
            locationListener,
        )
    }

    @SuppressLint("MissingPermission")
    private fun unregisterLocationListener() {
        locationManager.removeUpdates(locationListener)
    }

    private suspend fun recordPoint(location: Location, speedKmh: Double, nowMs: Long) {
        val currentSummary = summary ?: return
        val specs = profile ?: return
        val previous = lastPoint
        val altitude = if (location.hasAltitude()) location.altitude else null
        var kinematicPowerKw: Double? = null

        if (previous != null) {
            val dtMs = nowMs - previous.timestamp.toEpochMilliseconds()
            if (dtMs > 0) {
                val sample = energyUseCase(
                    MotionSample(
                        previous.speedKmh / 3.6,
                        previous.altitudeMeters ?: 0.0,
                        previous.timestamp,
                    ),
                    MotionSample(
                        speedKmh / 3.6,
                        altitude ?: previous.altitudeMeters ?: 0.0,
                        Instant.fromEpochMilliseconds(nowMs),
                    ),
                    specs,
                )
                kinematicPowerKw = sample.powerKw
                consumedEnergyJ += sample.deltaEnergyJ.coerceAtLeast(0.0)
                recoveredEnergyJ += sample.recoveredEnergyJ
                val deltaAltitude = (altitude ?: previous.altitudeMeters ?: 0.0) -
                    (previous.altitudeMeters ?: 0.0)
                if (deltaAltitude > 0) elevationGainM += deltaAltitude
                else elevationLossM += abs(deltaAltitude)
            }
        }

        maxSpeedKmh = maxOf(maxSpeedKmh, speedKmh)
        val powerKw = obdAggregator.freshPowerKw(nowMs, OBD_POWER_MAX_AGE_MS) ?: kinematicPowerKw
        val point = TripPoint(
            sequence = sequence++,
            latitude = location.latitude,
            longitude = location.longitude,
            speedKmh = speedKmh,
            altitudeMeters = altitude,
            powerKw = powerKw,
            timestamp = Instant.fromEpochMilliseconds(nowMs),
        )

        tripPersistMutex.withLock {
            val activeSummary = summary ?: return@withLock
            tripRepository.insertPoint(activeSummary.id, point)
            lastPoint = point
            val metrics = currentMetrics()
            val consumption = calculateTripConsumption(
                metrics = metrics,
                summary = activeSummary,
                specs = specs,
                endBatteryPct = liveBatteryPct,
                calibrationUseCase = calibrationUseCase,
            )
            val cost = calculateTripCost(consumption, metrics, tripCostPricing)
            tripRepository.updateTrip(
                Trip(
                    summary = activeSummary.copy(
                        telemetrySource = telemetrySource ?: activeSummary.telemetrySource,
                    ),
                    metrics = metrics.copy(
                        consumptionKwh100Km = consumption,
                        estimatedCostEur = cost,
                    ),
                ),
            )
        }
    }

    private fun reportAutoStartFailure(reason: TripAutoStartFailureReason) {
        runBlocking(Dispatchers.IO) {
            runCatching {
                detectionStore.saveAutoStartFailure(reason, System.currentTimeMillis())
            }
        }
        postTripAutoStartFailureNotification(this, tripAutoStartFailureMessage(reason))
    }

    private fun currentMetrics(
        now: Instant = Clock.System.now(),
        startTime: Instant? = summary?.startTime,
    ): TripMetrics {
        val distanceKm = obdAggregator.distanceKm(distanceM / 1_000.0)
        val elapsedMs = startTime?.let { start ->
            (now.toEpochMilliseconds() - start.toEpochMilliseconds()).coerceAtLeast(0L)
        } ?: 0L
        val durationSec = elapsedMs / 1_000L
        val gpsAverageSpeedKmh = if (durationSec > 0) distanceKm / (durationSec / 3_600.0) else 0.0
        val avgSpeedKmh = obdAggregator.averageSpeedKmh ?: gpsAverageSpeedKmh
        val effectiveMaxSpeedKmh = obdAggregator.maxSpeedKmh ?: maxSpeedKmh
        val energyConsumedKwh = if (obdAggregator.hasEnergyIntegration) {
            obdAggregator.consumedEnergyKwh
        } else {
            consumedEnergyJ / 3_600_000.0
        }
        val regeneratedKwh = if (obdAggregator.hasEnergyIntegration) {
            obdAggregator.regeneratedEnergyKwh
        } else {
            recoveredEnergyJ / 3_600_000.0
        }
        return TripMetrics(
            distanceKm = distanceKm,
            durationSec = durationSec,
            avgSpeedKmh = avgSpeedKmh,
            maxSpeedKmh = effectiveMaxSpeedKmh,
            elevationGainM = elevationGainM,
            elevationLossM = elevationLossM,
            energyConsumedKwh = energyConsumedKwh,
            regeneratedKwh = regeneratedKwh,
            avgBatteryTemperatureC = if (batteryTempCount > 0) {
                batteryTempSumC / batteryTempCount
            } else {
                null
            },
            avgCabinTemperatureC = if (cabinTempCount > 0) {
                cabinTempSumC / cabinTempCount
            } else {
                null
            },
        )
    }

    private fun maybeFinalizeIfIdle(nowMs: Long, reason: String) {
        if (!autoStarted) return
        if (summary == null) return
        val effectiveTimeoutMs = effectiveIdleTimeoutMs(
            configuredIdleTimeoutMs = idleTimeoutMs,
            vehicleBluetoothConnected = bluetoothMonitor.isConnected,
        )
        if (nowMs - lastMoveMs < effectiveTimeoutMs) return
        scope.launch { finalizeAndStop(reason = reason) }
    }

    private suspend fun stopServiceForegroundAndSelf() {
        recordingSession.markStopped()
        withContext(Dispatchers.Main) {
            unregisterLocationListener()
            bluetoothMonitor.unregister()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun finalizeAndStop(
        endTimeOverride: Instant? = null,
        reason: String = "arrêt",
    ) {
        finalizeMutex.withLock {
            val finishedSummary = summary
            if (finishedSummary == null) {
                stopRequested = true
                val job = startJob
                if (job == null || job.isCompleted) stopSelf()
                return@withLock
            }
            summary = null
            batteryObservationJob?.cancel()
            idleWatchdogJob?.cancel()
            bluetoothDisconnectJob?.cancel()
            bluetoothDisconnectJob = null
            val pointCount = sequence

            // Un trajet sans aucun point GPS (appui involontaire, démarrage sans mouvement)
            // ne doit pas rester dans l'historique.
            if (shouldDiscardEmptyTrip(pointCount)) {
                Log.d(
                    TAG,
                    "Trajet vide supprimé id=${finishedSummary.id} raison=$reason auto=$autoStarted",
                )
                tripPersistMutex.withLock {
                    tripRepository.discardEmptyActiveTrip(finishedSummary.id)
                }
                detectionStore.setAutoRecordingActive(false)
                WidgetUpdateScheduling.requestUpdate(applicationContext)
                runCatching { SyncScheduling.requestImmediate(applicationContext) }
                stopServiceForegroundAndSelf()
                return@withLock
            }

            val specs = profile
            val endSnapshot = readTelemetrySnapshot(preferCache = false)
            endSnapshot?.recordableSource()?.let { telemetrySource = it }
            obdAggregator.record(endSnapshot)
            val endBattery = endSnapshot?.batteryPct
            val endTime = endTimeOverride ?: Clock.System.now()
            val metrics = currentMetrics(now = endTime, startTime = finishedSummary.startTime)
            val consumption = calculateTripConsumption(
                metrics = metrics,
                summary = finishedSummary,
                specs = specs,
                endBatteryPct = endBattery,
                calibrationUseCase = calibrationUseCase,
            )
            val cost = calculateTripCost(consumption, metrics, tripCostPricing)

            tripPersistMutex.withLock {
                tripRepository.updateTrip(
                    Trip(
                        summary = finishedSummary.copy(
                            endTime = endTime,
                            endBatteryPct = endBattery,
                            telemetrySource = telemetrySource ?: finishedSummary.telemetrySource,
                        ),
                        metrics = metrics.copy(
                            consumptionKwh100Km = consumption,
                            estimatedCostEur = cost,
                        ),
                    ),
                )
            }
            detectionStore.setAutoRecordingActive(false)
            TripPostStopRefreshWorker.schedule(applicationContext, finishedSummary.id)
            WidgetUpdateScheduling.requestUpdate(applicationContext)
            runCatching { SyncScheduling.requestImmediate(applicationContext) }
            Log.d(
                TAG,
                "Trajet finalisé id=${finishedSummary.id} raison=$reason auto=$autoStarted " +
                    "points=$pointCount distanceKm=${"%.2f".format(metrics.distanceKm)} " +
                    "dureeSec=${metrics.durationSec}",
            )
            stopServiceForegroundAndSelf()
        }
    }

    private suspend fun readTelemetrySnapshot(preferCache: Boolean): TelemetrySnapshot? {
        suspend fun cached(): TelemetrySnapshot? = withTimeoutOrNull(CACHE_SNAPSHOT_TIMEOUT_MS) {
            runCatching { telemetryRepository.observeSnapshot().first() }.getOrNull()
        }

        suspend fun fresh(): TelemetrySnapshot? = withTimeoutOrNull(FRESH_SNAPSHOT_TIMEOUT_MS) {
            runCatching { telemetryRepository.snapshot() }.getOrNull()
        }

        return if (preferCache) cached() ?: fresh() else fresh() ?: cached()
    }

    private fun TelemetrySnapshot.recordableSource(): TelemetrySource? {
        val hasData = batteryPct != null ||
            rangeKm != null ||
            odometerKm != null ||
            details?.battery != null ||
            obd?.hasMeasurement() == true
        return if (hasData) source else null
    }

    override fun onDestroy() {
        recordingSession.markStopped()
        bluetoothMonitor.unregister()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TripRecordingService"
        const val ACTION_START = "com.activa73.evdata.action.START_TRIP"
        const val ACTION_STOP = "com.activa73.evdata.action.STOP_TRIP"
        const val EXTRA_AUTO_STARTED = "com.activa73.evdata.extra.AUTO_STARTED"
        const val NOTIFICATION_ID = 1
        const val SAMPLE_INTERVAL_MS = 3_000L
        const val INITIAL_LOCATION_MAX_AGE_MS = 10_000L
        const val DEFAULT_IDLE_TIMEOUT_MS = 2 * 60_000L
        const val CACHE_SNAPSHOT_TIMEOUT_MS = 1_000L
        const val FRESH_SNAPSHOT_TIMEOUT_MS = 3_000L
        const val BATTERY_POLL_TIMEOUT_MS = 15_000L
        const val ACTIVE_BATTERY_POLL_INTERVAL_MS = 30_000L
        const val OBD_POWER_MAX_AGE_MS = 45_000L
        const val IDLE_WATCHDOG_INTERVAL_MS = 20_000L
        const val EARTH_RADIUS_M = 6_371_000.0

        fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            return EARTH_RADIUS_M * 2 * sqrt(a)
        }
    }
}

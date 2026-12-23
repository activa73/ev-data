package com.r5companion.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.r5companion.MainActivity
import com.r5companion.data.datastore.TripDetectionStore
import com.r5companion.data.worker.SyncScheduling
import com.r5companion.data.worker.TripPostStopRefreshWorker
import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.TripMetrics
import com.r5companion.domain.model.TripPoint
import com.r5companion.domain.model.TripSummary
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.TripRepository
import com.r5companion.domain.usecase.CalibrateTripEnergyUseCase
import com.r5companion.domain.usecase.ComputeEnergyUseCase
import com.r5companion.domain.usecase.ComputeTripCostUseCase
import com.r5companion.domain.usecase.MotionSample
import com.r5companion.domain.usecase.TripCostPricing
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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
            val motionState = vehicleMotionState
            val decision = decideTraceRecording(
                autoStarted = autoStarted,
                bluetoothDisconnected = bluetoothDisconnectedAtMs != null,
                gps = assessment,
                telemetryMoving = motionState.lastMoving,
                telemetryAgeMs = motionState.lastUpdatedAtMs?.let { nowMs - it },
            )
            if (!decision.recordTrace) {
                if (autoStarted) {
                    lastPoint = null
                    lastSampleMs = 0L
                    if (summary != null && nowMs - lastMoveMs >= idleTimeoutMs) {
                        scope.launch { finalizeAndStop() }
                    }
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

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            if (action != BluetoothDevice.ACTION_ACL_CONNECTED &&
                action != BluetoothDevice.ACTION_ACL_DISCONNECTED
            ) {
                return
            }
            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            }
            val mac = runCatching { device?.address }.getOrNull()
            val configured = vehicleBluetoothMac
            if (configured.isNullOrBlank() || mac.isNullOrBlank() ||
                !configured.equals(mac, ignoreCase = true)
            ) {
                return
            }
            when (action) {
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> onVehicleBluetoothDisconnected()
                BluetoothDevice.ACTION_ACL_CONNECTED -> onVehicleBluetoothReconnected()
            }
        }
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
    private var lastSampleMs = 0L
    private var lastMoveMs = 0L
    private var idleTimeoutMs = DEFAULT_IDLE_TIMEOUT_MS
    private var lastFixLatitude: Double? = null
    private var lastFixLongitude: Double? = null
    private var lastFixTimestampMs = 0L
    private var autoStarted = false
    private var stopRequested = false
    private var startJob: Job? = null
    private var liveBatteryPct: Int? = null
    private var tripCostPricing: TripCostPricing? = null
    private var batteryObservationJob: Job? = null
    @Volatile
    private var vehicleBluetoothMac: String? = null
    @Volatile
    private var bluetoothDisconnectedAtMs: Long? = null
    private var bluetoothReceiverRegistered = false
    private var bluetoothDisconnectJob: Job? = null
    @Volatile
    private var vehicleMotionState = VehicleMotionTrackerState()
    private val finalizeMutex = Mutex()
    private val tripPersistMutex = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording(intent)
            ACTION_STOP -> scope.launch { finalizeAndStop() }
        }
        return START_STICKY
    }

    private fun startRecording(intent: Intent?) {
        if (summary != null) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return
        }
        createChannel()
        val foregroundStarted = runCatching {
            startForeground(NOTIFICATION_ID, buildNotification("Enregistrement du trajet en cours"))
        }.isSuccess
        if (!foregroundStarted) {
            stopSelf()
            return
        }

        autoStarted = intent?.getBooleanExtra(EXTRA_AUTO_STARTED, false) == true
        stopRequested = false
        lastFixLatitude = null
        lastFixLongitude = null
        lastFixTimestampMs = 0L
        vehicleBluetoothMac = null
        bluetoothDisconnectedAtMs = null
        bluetoothDisconnectJob?.cancel()
        bluetoothDisconnectJob = null
        vehicleMotionState = VehicleMotionTrackerState()

        startJob = scope.launch {
            detectionStore.setAutoRecordingActive(autoStarted)
            val specs = settingsRepository.activeProfile()
            val settings = settingsRepository.settings.first()
            vehicleBluetoothMac = settings.bluetoothMacAddress?.trim()?.takeIf { it.isNotEmpty() }
            val startBattery = readBatteryPct(preferCache = true)
            liveBatteryPct = startBattery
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
            idleTimeoutMs = settings.idleTimeoutMin * 60_000L
            lastSampleMs = 0L
            lastMoveMs = System.currentTimeMillis()
            tripRepository.closeOpenTrips(now)
            tripRepository.insertTrip(Trip(summary = newSummary))
            observeBatteryDuringTrip(newSummary.id)

            withContext(Dispatchers.Main) {
                registerBluetoothReceiver()
                registerLocationListener()
            }
            if (stopRequested) finalizeAndStop()
        }
    }

    private fun observeBatteryDuringTrip(tripId: String) {
        batteryObservationJob?.cancel()
        batteryObservationJob = scope.launch {
            while (summary?.id == tripId) {
                val nowMs = System.currentTimeMillis()
                val snapshot = withTimeoutOrNull(BATTERY_POLL_TIMEOUT_MS) {
                    runCatching { telemetryRepository.snapshot() }.getOrNull()
                }
                if (summary?.id != tripId) break
                if (snapshot != null) {
                    vehicleMotionState = trackVehicleMotion(
                        state = vehicleMotionState,
                        snapshot = snapshot,
                        nowMs = nowMs,
                    ).state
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
        val disconnectAtMs = System.currentTimeMillis()
        bluetoothDisconnectedAtMs = disconnectAtMs
        lastPoint = null
        lastSampleMs = 0L
        bluetoothDisconnectJob?.cancel()
        bluetoothDisconnectJob = scope.launch {
            delay(BLUETOOTH_DISCONNECT_CONFIRM_MS)
            if (summary == null) return@launch
            val confirmedAt = bluetoothDisconnectedAtMs ?: return@launch
            bluetoothDisconnectedAtMs = null
            bluetoothDisconnectJob = null
            finalizeAndStop(endTimeOverride = Instant.fromEpochMilliseconds(confirmedAt))
        }
    }

    private fun onVehicleBluetoothReconnected() {
        if (!autoStarted) return
        bluetoothDisconnectedAtMs = null
        bluetoothDisconnectJob?.cancel()
        bluetoothDisconnectJob = null
    }

    private fun registerBluetoothReceiver() {
        if (bluetoothReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(bluetoothReceiver, filter)
            }
        }.isSuccess
        bluetoothReceiverRegistered = registered
    }

    private fun unregisterBluetoothReceiver() {
        if (!bluetoothReceiverRegistered) return
        runCatching { unregisterReceiver(bluetoothReceiver) }
        bluetoothReceiverRegistered = false
    }

    private suspend fun updateLiveTripMetrics() {
        tripPersistMutex.withLock {
            val currentSummary = summary ?: return@withLock
            val specs = profile ?: return@withLock
            val metrics = currentMetrics()
            val consumption = calibratedConsumption(
                metrics = metrics,
                summary = currentSummary,
                specs = specs,
                endBatteryPct = liveBatteryPct,
            )
            val cost = computeTripCost(consumption, metrics)
            tripRepository.updateTrip(
                Trip(
                    summary = currentSummary,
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
            scope.launch { finalizeAndStop() }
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
        var powerKw: Double? = null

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
                powerKw = sample.powerKw
                consumedEnergyJ += sample.deltaEnergyJ.coerceAtLeast(0.0)
                recoveredEnergyJ += sample.recoveredEnergyJ
                val deltaAltitude = (altitude ?: previous.altitudeMeters ?: 0.0) -
                    (previous.altitudeMeters ?: 0.0)
                if (deltaAltitude > 0) elevationGainM += deltaAltitude
                else elevationLossM += abs(deltaAltitude)
            }
        }

        maxSpeedKmh = maxOf(maxSpeedKmh, speedKmh)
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
            val consumption = calibratedConsumption(
                metrics = metrics,
                summary = activeSummary,
                specs = specs,
                endBatteryPct = liveBatteryPct,
            )
            val cost = computeTripCost(consumption, metrics)
            tripRepository.updateTrip(
                Trip(
                    summary = activeSummary,
                    metrics = metrics.copy(
                        consumptionKwh100Km = consumption,
                        estimatedCostEur = cost,
                    ),
                ),
            )
        }
    }

    private fun currentMetrics(
        now: Instant = Clock.System.now(),
        startTime: Instant? = summary?.startTime,
    ): TripMetrics {
        val distanceKm = distanceM / 1_000.0
        val elapsedMs = startTime?.let { start ->
            (now.toEpochMilliseconds() - start.toEpochMilliseconds()).coerceAtLeast(0L)
        } ?: 0L
        val durationSec = elapsedMs / 1_000L
        val avg = if (durationSec > 0) distanceKm / (durationSec / 3_600.0) else 0.0
        return TripMetrics(
            distanceKm = distanceKm,
            durationSec = durationSec,
            avgSpeedKmh = avg,
            maxSpeedKmh = maxSpeedKmh,
            elevationGainM = elevationGainM,
            elevationLossM = elevationLossM,
            energyConsumedKwh = consumedEnergyJ / 3_600_000.0,
            regeneratedKwh = recoveredEnergyJ / 3_600_000.0,
        )
    }

    private fun calibratedConsumption(
        metrics: TripMetrics,
        summary: TripSummary,
        specs: VehicleSpecs?,
        endBatteryPct: Int?,
    ): Double? {
        val calibration = if (specs != null) {
            calibrationUseCase(
                estimatedEnergyKwh = metrics.energyConsumedKwh,
                distanceKm = metrics.distanceKm,
                startBatteryPct = summary.startBatteryPct,
                endBatteryPct = endBatteryPct,
                specs = specs,
            )
        } else {
            null
        }
        val energyKwh = when {
            calibration == null -> null
            calibration.applied -> calibration.energyKwh
            else -> (metrics.energyConsumedKwh - metrics.regeneratedKwh).coerceAtLeast(0.0)
        }
        return if (metrics.distanceKm > 0 && energyKwh != null) {
            (energyKwh / metrics.distanceKm * 100.0).coerceAtLeast(0.0)
        } else {
            null
        }
    }

    private fun computeTripCost(consumption: Double?, metrics: TripMetrics): Double? {
        if (consumption == null) return null
        val energyKwh = consumption / 100.0 * metrics.distanceKm
        val pricing = tripCostPricing ?: return null
        return pricing.costForEnergy(energyKwh).coerceAtLeast(0.0)
    }

    private suspend fun finalizeAndStop(endTimeOverride: Instant? = null) {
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
            bluetoothDisconnectedAtMs = null
            bluetoothDisconnectJob = null

            val specs = profile
            val endBattery = readBatteryPct(preferCache = false)
            val endTime = endTimeOverride ?: Clock.System.now()
            val metrics = currentMetrics(now = endTime, startTime = finishedSummary.startTime)
            val consumption = calibratedConsumption(
                metrics = metrics,
                summary = finishedSummary,
                specs = specs,
                endBatteryPct = endBattery,
            )
            val cost = computeTripCost(consumption, metrics)

            tripPersistMutex.withLock {
                tripRepository.updateTrip(
                    Trip(
                        summary = finishedSummary.copy(
                            endTime = endTime,
                            endBatteryPct = endBattery,
                        ),
                        metrics = metrics.copy(
                            consumptionKwh100Km = consumption,
                            estimatedCostEur = cost,
                        ),
                    ),
                )
            }
            detectionStore.setAutoRecordingActive(false)
            schedulePostStopRefresh(finishedSummary.id)
            runCatching { SyncScheduling.requestImmediate(applicationContext) }

            withContext(Dispatchers.Main) {
                unregisterLocationListener()
                unregisterBluetoothReceiver()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun schedulePostStopRefresh(tripId: String) {
        val workManager = WorkManager.getInstance(applicationContext)
        listOf(POST_STOP_REFRESH_1_S, POST_STOP_REFRESH_2_S).forEach { delaySec ->
            val request = OneTimeWorkRequestBuilder<TripPostStopRefreshWorker>()
                .setInitialDelay(delaySec, TimeUnit.SECONDS)
                .setInputData(workDataOf(TripPostStopRefreshWorker.KEY_TRIP_ID to tripId))
                .build()
            workManager.enqueueUniqueWork(
                "trip_post_stop_refresh_${tripId}_$delaySec",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    private suspend fun readBatteryPct(preferCache: Boolean): Int? {
        suspend fun cached(): Int? = withTimeoutOrNull(CACHE_SNAPSHOT_TIMEOUT_MS) {
            telemetryRepository.observeSnapshot().first().batteryPct
        }

        suspend fun fresh(): Int? = withTimeoutOrNull(FRESH_SNAPSHOT_TIMEOUT_MS) {
            runCatching { telemetryRepository.snapshot() }.getOrNull()?.batteryPct
        }

        return if (preferCache) cached() ?: fresh() else fresh() ?: cached()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Enregistrement trajet",
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("EV Data")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setOngoing(true)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    android.app.PendingIntent.FLAG_IMMUTABLE or
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()

    override fun onDestroy() {
        unregisterBluetoothReceiver()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.r5companion.action.START_TRIP"
        const val ACTION_STOP = "com.r5companion.action.STOP_TRIP"
        const val EXTRA_AUTO_STARTED = "com.r5companion.extra.AUTO_STARTED"
        const val CHANNEL_ID = "trip_recording"
        const val NOTIFICATION_ID = 1
        const val SAMPLE_INTERVAL_MS = 3_000L
        const val INITIAL_LOCATION_MAX_AGE_MS = 10_000L
        const val DEFAULT_IDLE_TIMEOUT_MS = 10 * 60_000L
        const val CACHE_SNAPSHOT_TIMEOUT_MS = 1_000L
        const val FRESH_SNAPSHOT_TIMEOUT_MS = 3_000L
        const val BATTERY_POLL_TIMEOUT_MS = 15_000L
        const val ACTIVE_BATTERY_POLL_INTERVAL_MS = 30_000L
        const val POST_STOP_REFRESH_1_S = 60L
        const val POST_STOP_REFRESH_2_S = 180L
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

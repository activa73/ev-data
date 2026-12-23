package com.r5companion.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.r5companion.MainActivity
import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.TripMetrics
import com.r5companion.domain.model.TripPoint
import com.r5companion.domain.model.TripSummary
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.TripRepository
import com.r5companion.domain.usecase.CalibrateTripEnergyUseCase
import com.r5companion.domain.usecase.ComputeEnergyUseCase
import com.r5companion.domain.usecase.MotionSample
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var telemetryRepository: TelemetryRepository
    @Inject lateinit var energyUseCase: ComputeEnergyUseCase
    @Inject lateinit var calibrationUseCase: CalibrateTripEnergyUseCase

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val locationManager: LocationManager by lazy {
        getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val speedKmh = if (location.hasSpeed()) location.speed * 3.6 else 0.0
            val nowMs = System.currentTimeMillis()

            if (speedKmh < MIN_MOVING_SPEED_KMH) {
                if (nowMs - lastMoveMs >= idleTimeoutMs) {
                    scope.launch { finalizeAndStop() }
                }
                return
            }

            lastMoveMs = nowMs
            if (nowMs - lastSampleMs < SAMPLE_INTERVAL_MS) return
            lastSampleMs = nowMs
            scope.launch { recordPoint(location, speedKmh, nowMs) }
        }

        override fun onProviderDisabled(provider: String) = Unit
        override fun onProviderEnabled(provider: String) = Unit
    }

    private var summary: TripSummary? = null
    private var profile: VehicleSpecs? = null
    private var lastPoint: TripPoint? = null
    private var sequence = 0
    private var distanceM = 0.0
    private var durationMs = 0L
    private var maxSpeedKmh = 0.0
    private var elevationGainM = 0.0
    private var elevationLossM = 0.0
    private var energyJ = 0.0
    private var recoveredEnergyJ = 0.0
    private var lastSampleMs = 0L
    private var lastMoveMs = 0L
    private var idleTimeoutMs = DEFAULT_IDLE_TIMEOUT_MS

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_STOP -> scope.launch { finalizeAndStop() }
        }
        return START_STICKY
    }

    private fun startRecording() {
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

        scope.launch {
            val specs = settingsRepository.activeProfile()
            val settings = settingsRepository.settings.first()
            val startBattery = runCatching { telemetryRepository.snapshot() }.getOrNull()?.batteryPct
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

            profile = specs
            summary = newSummary
            recoveredEnergyJ = 0.0
            idleTimeoutMs = settings.idleTimeoutMin * 60_000L
            lastSampleMs = System.currentTimeMillis()
            lastMoveMs = lastSampleMs
            tripRepository.insertTrip(Trip(summary = newSummary))

            withContext(Dispatchers.Main) { registerLocationListener() }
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
                energyJ += sample.deltaEnergyJ
                recoveredEnergyJ += sample.recoveredEnergyJ
                distanceM += distanceMeters(
                    previous.latitude,
                    previous.longitude,
                    location.latitude,
                    location.longitude,
                )
                val deltaAltitude = (altitude ?: previous.altitudeMeters ?: 0.0) -
                    (previous.altitudeMeters ?: 0.0)
                if (deltaAltitude > 0) elevationGainM += deltaAltitude
                else elevationLossM += abs(deltaAltitude)
                durationMs += dtMs
            }
        }

        lastSampleMs = nowMs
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

        tripRepository.insertPoint(currentSummary.id, point)
        lastPoint = point
        tripRepository.updateTrip(Trip(summary = currentSummary, metrics = currentMetrics()))
    }

    private fun currentMetrics(): TripMetrics {
        val distanceKm = distanceM / 1_000.0
        val durationSec = durationMs / 1_000L
        val avg = if (durationSec > 0) distanceKm / (durationSec / 3_600.0) else 0.0
        return TripMetrics(
            distanceKm = distanceKm,
            durationSec = durationSec,
            avgSpeedKmh = avg,
            maxSpeedKmh = maxSpeedKmh,
            elevationGainM = elevationGainM,
            elevationLossM = elevationLossM,
            energyConsumedKwh = energyJ / 3_600_000.0,
            regeneratedKwh = recoveredEnergyJ / 3_600_000.0,
        )
    }

    private suspend fun finalizeAndStop() {
        val finishedSummary = summary ?: run {
            stopSelf()
            return
        }
        summary = null

        val specs = profile
        val endBattery = runCatching { telemetryRepository.snapshot() }.getOrNull()?.batteryPct
        val metrics = currentMetrics()
        val calibration = if (specs != null) {
            calibrationUseCase(
                estimatedEnergyKwh = metrics.energyConsumedKwh,
                distanceKm = metrics.distanceKm,
                startBatteryPct = finishedSummary.startBatteryPct,
                endBatteryPct = endBattery,
                specs = specs,
            )
        } else {
            null
        }
        val consumption = if (metrics.distanceKm > 0 && calibration != null) {
            calibration.energyKwh / metrics.distanceKm * 100.0
        } else {
            null
        }
        val tariff = settingsRepository.settings.first().tariffHpEurPerKwh
        val cost = consumption?.let { it / 100.0 * metrics.distanceKm * tariff }

        tripRepository.updateTrip(
            Trip(
                summary = finishedSummary.copy(
                    endTime = Clock.System.now(),
                    endBatteryPct = endBattery,
                ),
                metrics = metrics.copy(
                    consumptionKwh100Km = consumption,
                    estimatedCostEur = cost,
                ),
            )
        )

        withContext(Dispatchers.Main) {
            unregisterLocationListener()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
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
            .setContentTitle("R5 Connect")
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
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.r5companion.action.START_TRIP"
        const val ACTION_STOP = "com.r5companion.action.STOP_TRIP"
        const val CHANNEL_ID = "trip_recording"
        const val NOTIFICATION_ID = 1
        const val SAMPLE_INTERVAL_MS = 3_000L
        const val MIN_MOVING_SPEED_KMH = 1.0
        const val DEFAULT_IDLE_TIMEOUT_MS = 10 * 60_000L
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

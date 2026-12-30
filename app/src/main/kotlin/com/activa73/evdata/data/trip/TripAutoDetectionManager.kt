package com.activa73.evdata.data.trip

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.activa73.evdata.data.bluetooth.VehicleBluetoothConnection
import com.activa73.evdata.data.datastore.TripDetectionStore
import com.activa73.evdata.data.location.PHONE_MOVEMENT_CONFIRMATION_DELAY_MS
import com.activa73.evdata.data.location.PhoneMotionSample
import com.activa73.evdata.data.location.PhoneMotionSampler
import com.activa73.evdata.data.location.isConfirmedPhoneMovement
import com.activa73.evdata.data.location.isPhoneGpsMoving
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.TripAutoStartFailureReason
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TripAutoDetectionController
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.TripDetectionDecision
import com.activa73.evdata.service.TripAutoStartRequirements
import com.activa73.evdata.service.TripRecordingService
import com.activa73.evdata.service.postTripAutoStartFailureNotification
import com.activa73.evdata.service.tripAutoStartFailureMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Pilote le service d'enregistrement à partir du mouvement GPS réel du téléphone. */
@Singleton
class TripAutoDetectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tripRepository: TripRepository,
    private val settingsRepository: SettingsRepository,
    private val detectionStore: TripDetectionStore,
    private val phoneMotionSampler: PhoneMotionSampler,
) : TripAutoDetectionController {

    @Volatile
    private var lastStartAttemptMs = 0L

    override suspend fun evaluateCurrent(): TripDetectionDecision {
        val settings = runCatching { settingsRepository.settings.first() }.getOrNull()
        val source = settings?.telemetrySource
        // Mode démo local : aucune détection automatique de trajet.
        if (source == TelemetrySource.MOCK) return TripDetectionDecision.NONE
        val activeTrip = runCatching { tripRepository.findActiveTrip() }.getOrNull() != null
        if (activeTrip) return TripDetectionDecision.NONE

        // Un trajet ne démarre automatiquement que dans le véhicule suivi :
        // sa connexion Bluetooth configurée doit être active.
        val vehicleMac = settings?.bluetoothMacAddress?.trim()?.takeIf { it.isNotEmpty() }
        if (vehicleMac == null) {
            Log.d(TAG, "Démarrage automatique ignoré : Bluetooth du véhicule non configuré")
            return TripDetectionDecision.NONE
        }
        if (!VehicleBluetoothConnection.isConnected(context, vehicleMac)) {
            Log.d(TAG, "Démarrage automatique ignoré : Bluetooth du véhicule non connecté")
            return TripDetectionDecision.NONE
        }

        val firstSample = phoneMotionSampler.currentSample() ?: return TripDetectionDecision.NONE
        logSample("premier relevé", firstSample)
        if (!isPhoneGpsMoving(firstSample.speedKmh)) return TripDetectionDecision.NONE

        delay(PHONE_MOVEMENT_CONFIRMATION_DELAY_MS)
        val secondSample = phoneMotionSampler.currentSample(
            minElapsedRealtimeNanos = firstSample.elapsedRealtimeNanos,
        ) ?: run {
            Log.d(TAG, "Mouvement GPS non confirmé : second relevé indisponible")
            return TripDetectionDecision.NONE
        }
        logSample("confirmation", secondSample)
        if (!isConfirmedPhoneMovement(firstSample, secondSample)) {
            Log.d(TAG, "Mouvement GPS non confirmé, pas de démarrage")
            return TripDetectionDecision.NONE
        }

        Log.d(
            TAG,
            "Mouvement GPS confirmé (${"%.1f".format(firstSample.speedKmh)} km/h), démarrage automatique",
        )
        startRecording()
        return TripDetectionDecision.START
    }

    private fun logSample(label: String, sample: PhoneMotionSample) {
        Log.d(
            TAG,
            "Relevé GPS ($label) : provider=${sample.provider} " +
                "âge=${sample.ageMs}ms accuracy=${sample.accuracyMeters} " +
                "speed=${sample.speedKmh?.let { "%.1f".format(it) } ?: "?"} km/h " +
                "speedAccuracy=${sample.speedAccuracyMps} m/s",
        )
    }

    private suspend fun startRecording() {
        val requirements = TripAutoStartRequirements.check(context)
        val inForeground = TripAutoStartRequirements.isAppInForeground()
        val blockedReason = when {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED ->
                TripAutoStartFailureReason.LOCATION_PERMISSION
            !requirements.locationEnabled -> TripAutoStartFailureReason.LOCATION_DISABLED
            inForeground -> null
            !requirements.ignoringBatteryOptimizations ->
                TripAutoStartFailureReason.BACKGROUND_RESTRICTED
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !requirements.backgroundLocationGranted ->
                TripAutoStartFailureReason.BACKGROUND_LOCATION_PERMISSION
            else -> null
        }
        if (blockedReason != null) {
            reportStartFailure(blockedReason)
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastStartAttemptMs < START_THROTTLE_MS) return
        lastStartAttemptMs = now
        val intent = Intent(context, TripRecordingService::class.java).apply {
            action = TripRecordingService.ACTION_START
            putExtra(TripRecordingService.EXTRA_AUTO_STARTED, true)
        }
        runCatching { ContextCompat.startForegroundService(context, intent) }
            .onFailure { throwable ->
                Log.w(TAG, "Démarrage service trajet impossible", throwable)
                val reason = when {
                    throwable is SecurityException ->
                        TripAutoStartFailureReason.SERVICE_FOREGROUND_REFUSED
                    throwable.javaClass.simpleName ==
                        "ForegroundServiceStartNotAllowedException" ->
                        TripAutoStartFailureReason.BACKGROUND_RESTRICTED
                    else -> TripAutoStartFailureReason.SERVICE_START_REFUSED
                }
                reportStartFailure(reason)
            }
    }

    private suspend fun reportStartFailure(reason: TripAutoStartFailureReason) {
        Log.w(TAG, "Démarrage automatique du trajet impossible : ${reason.name}")
        detectionStore.saveAutoStartFailure(reason, System.currentTimeMillis())
        postTripAutoStartFailureNotification(context, tripAutoStartFailureMessage(reason))
    }

    private companion object {
        const val TAG = "TripAutoDetection"
        const val START_THROTTLE_MS = 15_000L
    }
}

package com.activa73.evdata.data.trip

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.activa73.evdata.data.datastore.TripDetectionStore
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.TripAutoStartFailureReason
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.repository.TripAutoDetectionController
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.EvaluateTripStateUseCase
import com.activa73.evdata.domain.usecase.TripDetectionDecision
import com.activa73.evdata.service.TripAutoStartRequirements
import com.activa73.evdata.service.TripRecordingService
import com.activa73.evdata.service.postTripAutoStartFailureNotification
import com.activa73.evdata.service.tripAutoStartFailureMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Pilote le service d'enregistrement selon l'état réel du véhicule (data télémétrie). */
@Singleton
class TripAutoDetectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val telemetryRepository: TelemetryRepository,
    private val tripRepository: TripRepository,
    private val settingsRepository: SettingsRepository,
    private val detectionStore: TripDetectionStore,
    private val evaluateTripStateUseCase: EvaluateTripStateUseCase,
) : TripAutoDetectionController {

    @Volatile
    private var lastStartAttemptMs = 0L

    override suspend fun evaluate(snapshot: TelemetrySnapshot): TripDetectionDecision {
        // Mode démo local : aucune détection automatique de trajet.
        if (snapshot.source == TelemetrySource.MOCK) return TripDetectionDecision.NONE
        val state = detectionStore.load()
        val idleTimeoutMs = settingsRepository.settings.first().idleTimeoutMin * 60_000L
        val activeTrip = tripRepository.findActiveTrip()
        val evaluation = evaluateTripStateUseCase(
            snapshot = snapshot,
            state = state,
            activeTrip = activeTrip != null,
            idleTimeoutMs = idleTimeoutMs,
            autoRecording = detectionStore.isAutoRecordingActive(),
        )
        detectionStore.save(evaluation.state)

        return when (evaluation.decision) {
            TripDetectionDecision.START -> {
                startRecording()
                evaluation.decision
            }

            TripDetectionDecision.STOP -> {
                stopRecording(snapshot, activeTrip)
                evaluation.decision
            }

            TripDetectionDecision.NONE -> evaluation.decision
        }
    }

    override suspend fun evaluateCurrent(): TripDetectionDecision {
        val snapshot = runCatching { telemetryRepository.snapshot() }.getOrNull()
            ?: return TripDetectionDecision.NONE
        return evaluate(snapshot)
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

    private suspend fun stopRecording(snapshot: TelemetrySnapshot, activeTrip: com.activa73.evdata.domain.model.Trip?) {
        val intent = Intent(context, TripRecordingService::class.java).apply {
            action = TripRecordingService.ACTION_STOP
        }
        val requested = runCatching { context.startService(intent) }.isSuccess
        if (!requested && activeTrip != null) {
            tripRepository.updateTrip(
                activeTrip.copy(summary = activeTrip.summary.copy(endTime = snapshot.timestamp)),
            )
            SyncScheduling.requestImmediate(context)
        }
    }

    private companion object {
        const val TAG = "TripAutoDetection"
        const val START_THROTTLE_MS = 15_000L
    }
}

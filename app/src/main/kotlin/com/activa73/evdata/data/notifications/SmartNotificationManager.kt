package com.activa73.evdata.data.notifications

import android.content.Context
import android.util.Log
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TripRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Évalue les notifications intelligentes à partir des snapshots et des recharges. */
@Singleton
class SmartNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val tripRepository: TripRepository,
    private val stateStore: NotificationStateStore,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var lowBatteryConfirmationCount = 0

    fun onTelemetrySnapshot(snapshot: TelemetrySnapshot) {
        scope.launch {
            runCatching { evaluateSnapshot(snapshot) }
        }
    }

    internal suspend fun evaluateSnapshot(snapshot: TelemetrySnapshot) {
        if (snapshot.source == TelemetrySource.MOCK) return
        mutex.withLock {
            val settings = settingsRepository.settings.first()
            evaluateLowBattery(snapshot, settings)
            evaluatePlugReminder(snapshot, settings)
        }
    }

    suspend fun onChargingSnapshot(
        chargeId: String,
        snapshot: TelemetrySnapshot,
        settings: UserSettings,
    ) {
        if (snapshot.source == TelemetrySource.MOCK ||
            snapshot.chargingStatus != ChargingStatus.CHARGING ||
            !settings.notifyChargeComplete
        ) {
            return
        }
        mutex.withLock {
            val battery = snapshot.batteryPct ?: return@withLock
            val target = snapshot.details?.evSettings?.socTargetPct ?: return@withLock
            if (shouldNotifySocTarget(battery, target) &&
                !stateStore.isSocTargetNotified(chargeId)
            ) {
                SmartNotificationPoster.postSocTargetReached(context, battery, target)
                stateStore.setSocTargetNotified(chargeId)
            }
        }
    }

    suspend fun onChargeFinished(
        chargeId: String,
        snapshot: TelemetrySnapshot,
        settings: UserSettings,
    ) {
        if (snapshot.source == TelemetrySource.MOCK) return
        mutex.withLock {
            val targetAlreadyNotified = stateStore.isSocTargetNotified(chargeId)
            stateStore.clearSocTargetNotified()
            if (!settings.notifyChargeComplete || targetAlreadyNotified) return@withLock
            SmartNotificationPoster.postChargeComplete(context, snapshot.batteryPct)
        }
    }

    private fun evaluateLowBattery(
        snapshot: TelemetrySnapshot,
        settings: UserSettings,
    ) {
        val battery = snapshot.batteryPct ?: return
        val threshold = settings.lowBatteryThresholdPct
        val wasNotified = stateStore.isLowBatteryNotified()
        if (shouldResetLowBatteryAlert(battery, threshold, snapshot.chargingStatus)) {
            if (wasNotified) {
                SmartNotificationPoster.cancelLowBattery(context)
            }
            stateStore.setLowBatteryNotified(false)
            lowBatteryConfirmationCount = 0
            return
        }
        if (!settings.notifyLowBattery) {
            if (wasNotified) {
                SmartNotificationPoster.cancelLowBattery(context)
                stateStore.setLowBatteryNotified(false)
            }
            lowBatteryConfirmationCount = 0
            return
        }
        if (wasNotified) return
        if (!shouldNotifyLowBattery(battery, threshold, snapshot.chargingStatus)) {
            lowBatteryConfirmationCount = 0
            return
        }
        lowBatteryConfirmationCount++
        Log.d(
            TAG,
            "Batterie faible candidate : $battery % (seuil $threshold %, " +
                "source=${snapshot.source}, confirmation=$lowBatteryConfirmationCount/" +
                "$LOW_BATTERY_CONFIRMATION_COUNT)",
        )
        if (lowBatteryConfirmationCount < LOW_BATTERY_CONFIRMATION_COUNT) return
        SmartNotificationPoster.postLowBattery(context, battery, threshold)
        stateStore.setLowBatteryNotified(true)
        lowBatteryConfirmationCount = 0
    }

    private suspend fun evaluatePlugReminder(
        snapshot: TelemetrySnapshot,
        settings: UserSettings,
    ) {
        if (!settings.notifyPlugReminder) return
        val homeLatitude = settings.homeLatitude ?: return
        val homeLongitude = settings.homeLongitude ?: return
        if (snapshot.chargingStatus == ChargingStatus.UNKNOWN) return
        val now = Clock.System.now()
        val localDateTime = Instant.ofEpochMilli(now.toEpochMilliseconds())
            .atZone(ZoneId.systemDefault())
        if (!isPlugReminderDue(
                currentHour = localDateTime.hour,
                currentMinute = localDateTime.minute,
                reminderHour = settings.plugReminderHour,
                reminderMinute = settings.plugReminderMinute,
            )
        ) {
            return
        }
        val dateKey = localDateTime.toLocalDate().toString()
        if (stateStore.lastPlugReminderDate() == dateKey) return
        if (!isAtHome(
                latitude = snapshot.latitude,
                longitude = snapshot.longitude,
                homeLatitude = homeLatitude,
                homeLongitude = homeLongitude,
            )
        ) {
            return
        }
        val tripActive = runCatching { tripRepository.findActiveTrip() != null }
            .getOrDefault(false)
        if (tripActive) return
        if (isVehicleAlreadyPlugged(
                chargingStatus = snapshot.chargingStatus,
                plugStatus = snapshot.details?.battery?.plugStatus,
            )
        ) {
            stateStore.setLastPlugReminderDate(dateKey)
            return
        }
        SmartNotificationPoster.postPlugReminder(context)
        stateStore.setLastPlugReminderDate(dateKey)
    }

    private companion object {
        const val TAG = "SmartNotification"
    }
}

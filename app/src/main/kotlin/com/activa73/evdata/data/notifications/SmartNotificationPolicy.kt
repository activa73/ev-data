package com.activa73.evdata.data.notifications

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.util.Geo

internal const val LOW_BATTERY_RESET_MARGIN_PCT = 5
internal const val LOW_BATTERY_CONFIRMATION_COUNT = 2
internal const val HOME_REMINDER_RADIUS_METERS = 150.0

internal fun isPlausibleBatteryPct(batteryPct: Int?): Boolean =
    batteryPct != null && batteryPct in 1..100

internal fun shouldNotifySocTarget(
    batteryPct: Int?,
    targetPct: Int?,
): Boolean = batteryPct != null && targetPct != null && batteryPct >= targetPct

internal fun shouldNotifyLowBattery(
    batteryPct: Int?,
    thresholdPct: Int,
    chargingStatus: ChargingStatus,
): Boolean = isPlausibleBatteryPct(batteryPct) &&
    chargingStatus != ChargingStatus.CHARGING &&
    chargingStatus != ChargingStatus.COMPLETE &&
    batteryPct!! <= thresholdPct

internal fun shouldResetLowBatteryAlert(
    batteryPct: Int?,
    thresholdPct: Int,
    chargingStatus: ChargingStatus,
): Boolean = chargingStatus == ChargingStatus.CHARGING ||
    chargingStatus == ChargingStatus.COMPLETE ||
    (batteryPct != null && batteryPct >= thresholdPct + LOW_BATTERY_RESET_MARGIN_PCT)

internal fun isPlugReminderDue(
    currentHour: Int,
    currentMinute: Int,
    reminderHour: Int,
    reminderMinute: Int,
): Boolean = currentHour * 60 + currentMinute >= reminderHour * 60 + reminderMinute

internal fun isAtHome(
    latitude: Double?,
    longitude: Double?,
    homeLatitude: Double?,
    homeLongitude: Double?,
    radiusMeters: Double = HOME_REMINDER_RADIUS_METERS,
): Boolean {
    if (latitude == null || longitude == null ||
        homeLatitude == null || homeLongitude == null
    ) {
        return false
    }
    return Geo.distanceMeters(latitude, longitude, homeLatitude, homeLongitude) <= radiusMeters
}

internal fun isVehicleAlreadyPlugged(
    chargingStatus: ChargingStatus,
    plugStatus: Int?,
): Boolean = chargingStatus == ChargingStatus.CHARGING ||
    chargingStatus == ChargingStatus.COMPLETE ||
    plugStatus == 1

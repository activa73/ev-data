package com.activa73.evdata.data.notifications

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** État local anti-doublon des notifications intelligentes. */
@Singleton
class NotificationStateStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun isLowBatteryNotified(): Boolean = prefs.getBoolean(KEY_LOW_BATTERY_NOTIFIED, false)

    @Synchronized
    fun setLowBatteryNotified(notified: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_BATTERY_NOTIFIED, notified).apply()
    }

    @Synchronized
    fun isSocTargetNotified(chargeId: String): Boolean =
        prefs.getString(KEY_SOC_TARGET_CHARGE_ID, null) == chargeId

    @Synchronized
    fun setSocTargetNotified(chargeId: String) {
        prefs.edit().putString(KEY_SOC_TARGET_CHARGE_ID, chargeId).apply()
    }

    @Synchronized
    fun clearSocTargetNotified() {
        prefs.edit().remove(KEY_SOC_TARGET_CHARGE_ID).apply()
    }

    @Synchronized
    fun lastPlugReminderDate(): String? = prefs.getString(KEY_PLUG_REMINDER_DATE, null)

    @Synchronized
    fun setLastPlugReminderDate(date: String) {
        prefs.edit().putString(KEY_PLUG_REMINDER_DATE, date).apply()
    }

    private companion object {
        const val PREFS_NAME = "ev_data_notifications"
        const val KEY_LOW_BATTERY_NOTIFIED = "low_battery_notified"
        const val KEY_SOC_TARGET_CHARGE_ID = "soc_target_charge_id"
        const val KEY_PLUG_REMINDER_DATE = "plug_reminder_date"
    }
}

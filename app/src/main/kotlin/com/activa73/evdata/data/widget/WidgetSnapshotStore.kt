package com.activa73.evdata.data.widget

import android.content.Context
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class WidgetTelemetry(
    val batteryPct: Int? = null,
    val rangeKm: Double? = null,
    val chargingStatus: ChargingStatus = ChargingStatus.UNKNOWN,
    val chargingPowerKw: Double? = null,
    val plugStatus: Int? = null,
    val updatedAt: Instant? = null,
    val source: TelemetrySource? = null,
)

/** Cache léger du dernier snapshot pour alimenter le widget sans rappeler Kamereon. */
@Singleton
class WidgetSnapshotStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(snapshot: TelemetrySnapshot) {
        val editor = prefs.edit()
        putNullableInt(editor, KEY_BATTERY, snapshot.batteryPct)
        putNullableDouble(editor, KEY_RANGE, snapshot.rangeKm)
        editor.putString(KEY_CHARGING_STATUS, snapshot.chargingStatus.name)
        putNullableDouble(editor, KEY_CHARGING_POWER, snapshot.chargingPowerKw)
        putNullableInt(editor, KEY_PLUG_STATUS, snapshot.details?.battery?.plugStatus)
        editor.putLong(KEY_UPDATED_AT, snapshot.timestamp.toEpochMilliseconds())
        editor.putString(KEY_SOURCE, snapshot.source.name)
        editor.apply()
    }

    fun read(): WidgetTelemetry = WidgetTelemetry(
        batteryPct = readNullableInt(KEY_BATTERY),
        rangeKm = readNullableDouble(KEY_RANGE),
        chargingStatus = prefs.getString(KEY_CHARGING_STATUS, null)
            ?.let { name -> runCatching { ChargingStatus.valueOf(name) }.getOrNull() }
            ?: ChargingStatus.UNKNOWN,
        chargingPowerKw = readNullableDouble(KEY_CHARGING_POWER),
        plugStatus = readNullableInt(KEY_PLUG_STATUS),
        updatedAt = if (prefs.contains(KEY_UPDATED_AT)) {
            Instant.fromEpochMilliseconds(prefs.getLong(KEY_UPDATED_AT, 0L))
        } else {
            null
        },
        source = prefs.getString(KEY_SOURCE, null)
            ?.let { name -> runCatching { TelemetrySource.valueOf(name) }.getOrNull() },
    )

    private fun putNullableInt(
        editor: android.content.SharedPreferences.Editor,
        key: String,
        value: Int?,
    ) {
        if (value != null) editor.putInt(key, value) else editor.remove(key)
    }

    private fun putNullableDouble(
        editor: android.content.SharedPreferences.Editor,
        key: String,
        value: Double?,
    ) {
        if (value != null) editor.putFloat(key, value.toFloat()) else editor.remove(key)
    }

    private fun readNullableInt(key: String): Int? =
        if (prefs.contains(key)) prefs.getInt(key, 0) else null

    private fun readNullableDouble(key: String): Double? =
        if (prefs.contains(key)) prefs.getFloat(key, 0f).toDouble() else null

    private companion object {
        const val PREFS_NAME = "ev_data_widget"
        const val KEY_BATTERY = "battery_pct"
        const val KEY_RANGE = "range_km"
        const val KEY_CHARGING_STATUS = "charging_status"
        const val KEY_CHARGING_POWER = "charging_power_kw"
        const val KEY_PLUG_STATUS = "plug_status"
        const val KEY_UPDATED_AT = "updated_at_ms"
        const val KEY_SOURCE = "source"
    }
}

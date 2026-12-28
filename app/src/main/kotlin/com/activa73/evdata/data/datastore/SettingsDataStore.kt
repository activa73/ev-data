package com.activa73.evdata.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.r5SettingsDataStore: DataStore<Preferences> by preferencesDataStore("r5_settings")

class SettingsDataStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    val settings: Flow<UserSettings> = context.r5SettingsDataStore.data.map { prefs ->
        val profile = prefs[PROFILE_JSON]
            ?.let { runCatching { json.decodeFromString<VehicleSpecs>(it) }.getOrNull() }
            ?: VehicleProfilePresets.find(prefs[PROFILE_ID])

        UserSettings(
            activeProfile = profile,
            telemetrySource = runCatching {
                TelemetrySource.valueOf(prefs[TELEMETRY_SOURCE] ?: TelemetrySource.KAMEREON.name)
            }.getOrDefault(TelemetrySource.KAMEREON),
            bluetoothMacAddress = prefs[BLUETOOTH_MAC],
            tariffType = prefs[TARIFF_TYPE]
                ?.let { runCatching { ElectricityTariffType.valueOf(it) }.getOrNull() }
                ?: ElectricityTariffType.HP_HC,
            tariffStandardEurPerKwh = prefs[TARIFF_STANDARD] ?: 0.27,
            tariffHcEurPerKwh = prefs[TARIFF_HC] ?: 0.20,
            tariffHpEurPerKwh = prefs[TARIFF_HP] ?: 0.27,
            hcRanges = prefs[HC_RANGES]
                ?.let { runCatching { json.decodeFromString<List<HcTimeRange>>(it) }.getOrNull() }
                ?.takeIf { it.isNotEmpty() }
                ?: listOf(HcTimeRange.DEFAULT_NIGHT),
            thermalConsumptionL100 = prefs[THERMAL_CONSUMPTION] ?: 6.0,
            thermalFuelEurPerL = prefs[THERMAL_FUEL] ?: 1.80,
            idleTimeoutMin = prefs[IDLE_TIMEOUT_MIN] ?: 10,
            interfaceColor = prefs[INTERFACE_COLOR]
                ?.let { runCatching { InterfaceColor.valueOf(it) }.getOrNull() }
                ?: InterfaceColor.DEFAULT,
            driverName = prefs[DRIVER_NAME].orEmpty(),
            notifyChargeComplete = prefs[NOTIFY_CHARGE_COMPLETE] ?: true,
            notifyLowBattery = prefs[NOTIFY_LOW_BATTERY] ?: true,
            lowBatteryThresholdPct = (prefs[LOW_BATTERY_THRESHOLD] ?: 20).coerceIn(1, 100),
            notifyPlugReminder = prefs[NOTIFY_PLUG_REMINDER] ?: true,
            plugReminderHour = (prefs[PLUG_REMINDER_HOUR] ?: 21).coerceIn(0, 23),
            plugReminderMinute = (prefs[PLUG_REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
            homeLatitude = prefs[HOME_LATITUDE],
            homeLongitude = prefs[HOME_LONGITUDE],
            obdEnabled = prefs[OBD_ENABLED] ?: false,
            obdDeviceMacAddress = prefs[OBD_DEVICE_MAC],
        )
    }

    suspend fun setActiveProfile(specs: VehicleSpecs) {
        context.r5SettingsDataStore.edit { prefs ->
            prefs[PROFILE_ID] = specs.id
            prefs[PROFILE_JSON] = json.encodeToString(specs)
        }
    }

    suspend fun setTelemetrySource(source: TelemetrySource) {
        context.r5SettingsDataStore.edit { prefs -> prefs[TELEMETRY_SOURCE] = source.name }
    }

    suspend fun setBluetoothMacAddress(mac: String?) {
        context.r5SettingsDataStore.edit { prefs ->
            val normalized = mac?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            if (normalized == null) prefs.remove(BLUETOOTH_MAC) else prefs[BLUETOOTH_MAC] = normalized
        }
    }

    suspend fun setInterfaceColor(color: InterfaceColor) {
        context.r5SettingsDataStore.edit { prefs -> prefs[INTERFACE_COLOR] = color.name }
    }

    suspend fun setDriverName(name: String?) {
        context.r5SettingsDataStore.edit { prefs ->
            val normalized = name?.trim()?.takeIf { it.isNotBlank() }
            if (normalized == null) prefs.remove(DRIVER_NAME) else prefs[DRIVER_NAME] = normalized
        }
    }

    suspend fun setElectricityTariffSettings(
        type: ElectricityTariffType,
        standardEurPerKwh: Double,
        hcEurPerKwh: Double,
        hpEurPerKwh: Double,
        hcRanges: List<HcTimeRange>,
    ) {
        context.r5SettingsDataStore.edit { prefs ->
            prefs[TARIFF_TYPE] = type.name
            prefs[TARIFF_STANDARD] = standardEurPerKwh
            prefs[TARIFF_HC] = hcEurPerKwh
            prefs[TARIFF_HP] = hpEurPerKwh
            prefs[HC_RANGES] = json.encodeToString(hcRanges)
        }
    }

    suspend fun setThermalComparisonSettings(
        consumptionL100: Double,
        fuelEurPerL: Double,
    ) {
        context.r5SettingsDataStore.edit { prefs ->
            prefs[THERMAL_CONSUMPTION] = consumptionL100
            prefs[THERMAL_FUEL] = fuelEurPerL
        }
    }

    suspend fun setIdleTimeoutMin(minutes: Long) {
        context.r5SettingsDataStore.edit { prefs ->
            prefs[IDLE_TIMEOUT_MIN] = minutes.coerceAtLeast(1L)
        }
    }

    suspend fun setNotificationSettings(
        notifyChargeComplete: Boolean,
        notifyLowBattery: Boolean,
        lowBatteryThresholdPct: Int,
        notifyPlugReminder: Boolean,
        plugReminderHour: Int,
        plugReminderMinute: Int,
    ) {
        context.r5SettingsDataStore.edit { prefs ->
            prefs[NOTIFY_CHARGE_COMPLETE] = notifyChargeComplete
            prefs[NOTIFY_LOW_BATTERY] = notifyLowBattery
            prefs[LOW_BATTERY_THRESHOLD] = lowBatteryThresholdPct.coerceIn(1, 100)
            prefs[NOTIFY_PLUG_REMINDER] = notifyPlugReminder
            prefs[PLUG_REMINDER_HOUR] = plugReminderHour.coerceIn(0, 23)
            prefs[PLUG_REMINDER_MINUTE] = plugReminderMinute.coerceIn(0, 59)
        }
    }

    suspend fun setHomeLocation(latitude: Double?, longitude: Double?) {
        context.r5SettingsDataStore.edit { prefs ->
            if (latitude == null || longitude == null ||
                latitude !in -90.0..90.0 || longitude !in -180.0..180.0
            ) {
                prefs.remove(HOME_LATITUDE)
                prefs.remove(HOME_LONGITUDE)
            } else {
                prefs[HOME_LATITUDE] = latitude
                prefs[HOME_LONGITUDE] = longitude
            }
        }
    }

    suspend fun setObdEnabled(enabled: Boolean) {
        context.r5SettingsDataStore.edit { prefs -> prefs[OBD_ENABLED] = enabled }
    }

    suspend fun setObdDeviceMacAddress(mac: String?) {
        context.r5SettingsDataStore.edit { prefs ->
            val normalized = mac?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            if (normalized == null) prefs.remove(OBD_DEVICE_MAC) else prefs[OBD_DEVICE_MAC] = normalized
        }
    }

    private companion object {
        val PROFILE_ID = stringPreferencesKey("profile_id")
        val PROFILE_JSON = stringPreferencesKey("profile_json")
        val TELEMETRY_SOURCE = stringPreferencesKey("telemetry_source")
        val BLUETOOTH_MAC = stringPreferencesKey("bluetooth_mac")
        val INTERFACE_COLOR = stringPreferencesKey("interface_color")
        val TARIFF_TYPE = stringPreferencesKey("tariff_type")
        val TARIFF_STANDARD = doublePreferencesKey("tariff_standard")
        val TARIFF_HC = doublePreferencesKey("tariff_hc")
        val TARIFF_HP = doublePreferencesKey("tariff_hp")
        val HC_RANGES = stringPreferencesKey("hc_ranges")
        val THERMAL_CONSUMPTION = doublePreferencesKey("thermal_consumption_l100")
        val THERMAL_FUEL = doublePreferencesKey("thermal_fuel_eur_per_l")
        val IDLE_TIMEOUT_MIN = longPreferencesKey("idle_timeout_min")
        val DRIVER_NAME = stringPreferencesKey("driver_name")
        val NOTIFY_CHARGE_COMPLETE = booleanPreferencesKey("notify_charge_complete")
        val NOTIFY_LOW_BATTERY = booleanPreferencesKey("notify_low_battery")
        val LOW_BATTERY_THRESHOLD = intPreferencesKey("low_battery_threshold_pct")
        val NOTIFY_PLUG_REMINDER = booleanPreferencesKey("notify_plug_reminder")
        val PLUG_REMINDER_HOUR = intPreferencesKey("plug_reminder_hour")
        val PLUG_REMINDER_MINUTE = intPreferencesKey("plug_reminder_minute")
        val HOME_LATITUDE = doublePreferencesKey("home_latitude")
        val HOME_LONGITUDE = doublePreferencesKey("home_longitude")
        val OBD_ENABLED = booleanPreferencesKey("obd_enabled")
        val OBD_DEVICE_MAC = stringPreferencesKey("obd_device_mac")
    }
}

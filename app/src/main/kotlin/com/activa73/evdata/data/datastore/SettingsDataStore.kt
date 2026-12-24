package com.activa73.evdata.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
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
    }
}

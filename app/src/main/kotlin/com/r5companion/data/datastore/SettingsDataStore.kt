package com.r5companion.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.model.VehicleSpecs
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
                TelemetrySource.valueOf(prefs[TELEMETRY_SOURCE] ?: TelemetrySource.MOCK.name)
            }.getOrDefault(TelemetrySource.MOCK),
            bluetoothMacAddress = prefs[BLUETOOTH_MAC],
            defaultChargeLocation = runCatching {
                ChargeLocation.valueOf(prefs[CHARGE_LOCATION] ?: ChargeLocation.EXTERIEUR.name)
            }.getOrDefault(ChargeLocation.EXTERIEUR),
            homeLatitude = prefs[HOME_LAT],
            homeLongitude = prefs[HOME_LON],
            workLatitude = prefs[WORK_LAT],
            workLongitude = prefs[WORK_LON],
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

    suspend fun setChargeLocation(location: ChargeLocation) {
        context.r5SettingsDataStore.edit { prefs -> prefs[CHARGE_LOCATION] = location.name }
    }

    suspend fun setHomeCoordinates(latitude: Double?, longitude: Double?) {
        context.r5SettingsDataStore.edit { prefs ->
            if (latitude == null) prefs.remove(HOME_LAT) else prefs[HOME_LAT] = latitude
            if (longitude == null) prefs.remove(HOME_LON) else prefs[HOME_LON] = longitude
        }
    }

    suspend fun setWorkCoordinates(latitude: Double?, longitude: Double?) {
        context.r5SettingsDataStore.edit { prefs ->
            if (latitude == null) prefs.remove(WORK_LAT) else prefs[WORK_LAT] = latitude
            if (longitude == null) prefs.remove(WORK_LON) else prefs[WORK_LON] = longitude
        }
    }

    private companion object {
        val PROFILE_ID = stringPreferencesKey("profile_id")
        val PROFILE_JSON = stringPreferencesKey("profile_json")
        val TELEMETRY_SOURCE = stringPreferencesKey("telemetry_source")
        val BLUETOOTH_MAC = stringPreferencesKey("bluetooth_mac")
        val CHARGE_LOCATION = stringPreferencesKey("charge_location")
        val HOME_LAT = doublePreferencesKey("home_lat")
        val HOME_LON = doublePreferencesKey("home_lon")
        val WORK_LAT = doublePreferencesKey("work_lat")
        val WORK_LON = doublePreferencesKey("work_lon")
    }
}

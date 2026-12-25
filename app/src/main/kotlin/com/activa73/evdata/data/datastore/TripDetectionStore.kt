package com.activa73.evdata.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.activa73.evdata.domain.model.TripAutoStartFailure
import com.activa73.evdata.domain.model.TripAutoStartFailureReason
import com.activa73.evdata.domain.usecase.TripDetectionState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.r5TripDetectionDataStore: DataStore<Preferences> by
    preferencesDataStore("r5_trip_detection")

@Singleton
class TripDetectionStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dataStore = context.r5TripDetectionDataStore

    suspend fun load(): TripDetectionState {
        val prefs = dataStore.data.first()
        return TripDetectionState(
            lastOdometerKm = prefs[LAST_ODOMETER],
            lastLatitude = prefs[LAST_LAT],
            lastLongitude = prefs[LAST_LON],
            lastTimestampMs = prefs[LAST_TS],
            lastMovingTimestampMs = prefs[LAST_MOVING_TS],
        )
    }

    suspend fun isAutoRecordingActive(): Boolean =
        dataStore.data.first()[AUTO_RECORDING_ACTIVE] ?: false

    suspend fun setAutoRecordingActive(active: Boolean) {
        dataStore.edit { prefs ->
            prefs[AUTO_RECORDING_ACTIVE] = active
        }
    }

    val autoStartFailure: Flow<TripAutoStartFailure?> = dataStore.data.map { prefs ->
        val reason = TripAutoStartFailureReason.fromStorage(prefs[AUTO_START_FAILURE_REASON])
        val timestampMs = prefs[AUTO_START_FAILURE_TS]
        if (reason != TripAutoStartFailureReason.UNKNOWN && timestampMs != null) {
            TripAutoStartFailure(reason = reason, timestampMs = timestampMs)
        } else {
            null
        }
    }

    suspend fun saveAutoStartFailure(
        reason: TripAutoStartFailureReason,
        timestampMs: Long,
    ) {
        dataStore.edit { prefs ->
            prefs[AUTO_START_FAILURE_REASON] = reason.name
            prefs[AUTO_START_FAILURE_TS] = timestampMs
        }
    }

    suspend fun clearAutoStartFailure() {
        dataStore.edit { prefs ->
            prefs.remove(AUTO_START_FAILURE_REASON)
            prefs.remove(AUTO_START_FAILURE_TS)
        }
    }

    suspend fun save(state: TripDetectionState) {
        dataStore.edit { prefs ->
            update(prefs, LAST_ODOMETER, state.lastOdometerKm)
            update(prefs, LAST_LAT, state.lastLatitude)
            update(prefs, LAST_LON, state.lastLongitude)
            update(prefs, LAST_TS, state.lastTimestampMs)
            update(prefs, LAST_MOVING_TS, state.lastMovingTimestampMs)
        }
    }

    private fun update(prefs: androidx.datastore.preferences.core.MutablePreferences, key: Preferences.Key<Double>, value: Double?) {
        if (value == null) prefs.remove(key) else prefs[key] = value
    }

    private fun update(prefs: androidx.datastore.preferences.core.MutablePreferences, key: Preferences.Key<Long>, value: Long?) {
        if (value == null) prefs.remove(key) else prefs[key] = value
    }

    private companion object {
        val LAST_ODOMETER = doublePreferencesKey("last_odometer_km")
        val LAST_LAT = doublePreferencesKey("last_latitude")
        val LAST_LON = doublePreferencesKey("last_longitude")
        val LAST_TS = longPreferencesKey("last_timestamp_ms")
        val LAST_MOVING_TS = longPreferencesKey("last_moving_timestamp_ms")
        val AUTO_RECORDING_ACTIVE = booleanPreferencesKey("auto_recording_active")
        val AUTO_START_FAILURE_REASON = stringPreferencesKey("auto_start_failure_reason")
        val AUTO_START_FAILURE_TS = longPreferencesKey("auto_start_failure_ts")
    }
}

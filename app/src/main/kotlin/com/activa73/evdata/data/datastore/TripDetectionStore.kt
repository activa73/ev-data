package com.activa73.evdata.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.activa73.evdata.domain.model.TripAutoStartFailure
import com.activa73.evdata.domain.model.TripAutoStartFailureReason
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

    suspend fun isAutoRecordingActive(): Boolean =
        dataStore.data.first()[AUTO_RECORDING_ACTIVE] ?: false

    val autoRecordingActive: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[AUTO_RECORDING_ACTIVE] ?: false
    }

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

    private companion object {
        val AUTO_RECORDING_ACTIVE = booleanPreferencesKey("auto_recording_active")
        val AUTO_START_FAILURE_REASON = stringPreferencesKey("auto_start_failure_reason")
        val AUTO_START_FAILURE_TS = longPreferencesKey("auto_start_failure_ts")
    }
}

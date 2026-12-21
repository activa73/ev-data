package com.r5companion.data.repository

import com.r5companion.data.datastore.SettingsDataStore
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: SettingsDataStore,
) : SettingsRepository {

    override val settings: kotlinx.coroutines.flow.Flow<UserSettings> = dataStore.settings

    override val activeVehicleSpecs: kotlinx.coroutines.flow.Flow<VehicleSpecs> =
        settings.map { it.activeProfile }

    override suspend fun activeProfile(): VehicleSpecs = settings.first().activeProfile

    override suspend fun setTelemetrySource(source: TelemetrySource) =
        dataStore.setTelemetrySource(source)

    override suspend fun setActiveProfile(specs: VehicleSpecs) =
        dataStore.setActiveProfile(specs)

    override suspend fun setBluetoothMacAddress(mac: String?) =
        dataStore.setBluetoothMacAddress(mac)

    override suspend fun setChargeLocation(location: ChargeLocation) =
        dataStore.setChargeLocation(location)

    override suspend fun setHomeCoordinates(latitude: Double?, longitude: Double?) =
        dataStore.setHomeCoordinates(latitude, longitude)

    override suspend fun setWorkCoordinates(latitude: Double?, longitude: Double?) =
        dataStore.setWorkCoordinates(latitude, longitude)
}

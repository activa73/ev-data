package com.r5companion.domain.repository

import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.model.VehicleSpecs
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<UserSettings>
    val activeVehicleSpecs: Flow<VehicleSpecs>

    suspend fun activeProfile(): VehicleSpecs
    suspend fun setTelemetrySource(source: TelemetrySource)
    suspend fun setActiveProfile(specs: VehicleSpecs)
    suspend fun setBluetoothMacAddress(mac: String?)
    suspend fun setChargeLocation(location: ChargeLocation)
    suspend fun setHomeCoordinates(latitude: Double?, longitude: Double?)
    suspend fun setWorkCoordinates(latitude: Double?, longitude: Double?)
}

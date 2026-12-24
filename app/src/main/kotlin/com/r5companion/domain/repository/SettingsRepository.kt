package com.r5companion.domain.repository

import com.r5companion.domain.model.ElectricityTariffType
import com.r5companion.domain.model.HcTimeRange
import com.r5companion.domain.model.InterfaceColor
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
    suspend fun setInterfaceColor(color: InterfaceColor)
    suspend fun setDriverName(name: String?)
    suspend fun setElectricityTariffSettings(
        type: ElectricityTariffType,
        standardEurPerKwh: Double,
        hcEurPerKwh: Double,
        hpEurPerKwh: Double,
        hcRanges: List<HcTimeRange>,
    )
    suspend fun setThermalComparisonSettings(
        consumptionL100: Double,
        fuelEurPerL: Double,
    )
}

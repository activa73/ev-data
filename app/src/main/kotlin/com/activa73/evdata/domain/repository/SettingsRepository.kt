package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleSpecs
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
    suspend fun setIdleTimeoutMin(minutes: Long)
    suspend fun setNotificationSettings(
        notifyChargeComplete: Boolean,
        notifyLowBattery: Boolean,
        lowBatteryThresholdPct: Int,
        notifyPlugReminder: Boolean,
        plugReminderHour: Int,
        plugReminderMinute: Int,
    )
    suspend fun setHomeLocation(latitude: Double?, longitude: Double?)
    suspend fun setObdEnabled(enabled: Boolean)
    suspend fun setObdDeviceMacAddress(mac: String?)
}

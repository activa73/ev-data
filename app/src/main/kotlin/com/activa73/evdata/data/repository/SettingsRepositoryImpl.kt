package com.activa73.evdata.data.repository

import com.activa73.evdata.data.datastore.SettingsDataStore
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.repository.SettingsRepository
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

    override suspend fun setInterfaceColor(color: InterfaceColor) =
        dataStore.setInterfaceColor(color)

    override suspend fun setDriverName(name: String?) =
        dataStore.setDriverName(name)

    override suspend fun setElectricityTariffSettings(
        type: ElectricityTariffType,
        standardEurPerKwh: Double,
        hcEurPerKwh: Double,
        hpEurPerKwh: Double,
        hcRanges: List<HcTimeRange>,
    ) = dataStore.setElectricityTariffSettings(
        type = type,
        standardEurPerKwh = standardEurPerKwh,
        hcEurPerKwh = hcEurPerKwh,
        hpEurPerKwh = hpEurPerKwh,
        hcRanges = hcRanges,
    )

    override suspend fun setThermalComparisonSettings(
        consumptionL100: Double,
        fuelEurPerL: Double,
    ) = dataStore.setThermalComparisonSettings(
        consumptionL100 = consumptionL100,
        fuelEurPerL = fuelEurPerL,
    )

    override suspend fun setIdleTimeoutMin(minutes: Long) =
        dataStore.setIdleTimeoutMin(minutes)

    override suspend fun setNotificationSettings(
        notifyChargeComplete: Boolean,
        notifyLowBattery: Boolean,
        lowBatteryThresholdPct: Int,
        notifyPlugReminder: Boolean,
        plugReminderHour: Int,
        plugReminderMinute: Int,
    ) = dataStore.setNotificationSettings(
        notifyChargeComplete = notifyChargeComplete,
        notifyLowBattery = notifyLowBattery,
        lowBatteryThresholdPct = lowBatteryThresholdPct,
        notifyPlugReminder = notifyPlugReminder,
        plugReminderHour = plugReminderHour,
        plugReminderMinute = plugReminderMinute,
    )

    override suspend fun setHomeLocation(latitude: Double?, longitude: Double?) =
        dataStore.setHomeLocation(latitude, longitude)

    override suspend fun setObdEnabled(enabled: Boolean) =
        dataStore.setObdEnabled(enabled)

    override suspend fun setObdDeviceMacAddress(mac: String?) =
        dataStore.setObdDeviceMacAddress(mac)
}

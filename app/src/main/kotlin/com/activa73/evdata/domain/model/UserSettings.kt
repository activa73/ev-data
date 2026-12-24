package com.activa73.evdata.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class UserSettings(
    val activeProfile: VehicleSpecs,
    val telemetrySource: TelemetrySource = TelemetrySource.KAMEREON,
    val bluetoothMacAddress: String? = null,
    val tariffType: ElectricityTariffType = ElectricityTariffType.HP_HC,
    val tariffStandardEurPerKwh: Double = 0.27,
    val tariffHcEurPerKwh: Double = 0.20,
    val tariffHpEurPerKwh: Double = 0.27,
    val hcRanges: List<HcTimeRange> = listOf(HcTimeRange.DEFAULT_NIGHT),
    val thermalConsumptionL100: Double = 6.0,
    val thermalFuelEurPerL: Double = 1.80,
    val idleTimeoutMin: Long = 10,
    val interfaceColor: InterfaceColor = InterfaceColor.DEFAULT,
    val driverName: String = "",
)

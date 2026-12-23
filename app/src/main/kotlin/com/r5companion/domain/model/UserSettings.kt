package com.r5companion.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class UserSettings(
    val activeProfile: VehicleSpecs,
    val telemetrySource: TelemetrySource = TelemetrySource.MOCK,
    val bluetoothMacAddress: String? = null,
    val tariffHcEurPerKwh: Double = 0.20,
    val tariffHpEurPerKwh: Double = 0.27,
    val thermalConsumptionL100: Double = 6.0,
    val thermalFuelEurPerL: Double = 1.80,
    val idleTimeoutMin: Long = 10,
    val interfaceColor: InterfaceColor = InterfaceColor.DEFAULT,
)

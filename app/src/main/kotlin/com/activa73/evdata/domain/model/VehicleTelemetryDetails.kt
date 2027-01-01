package com.activa73.evdata.domain.model

import kotlinx.datetime.Instant

/** Données détaillées issues des endpoints Kamereon disponibles pour le véhicule. */
data class VehicleTelemetryDetails(
    val battery: BatteryTelemetry? = null,
    val evSettings: EvSettingsTelemetry? = null,
    val climate: ClimateTelemetry? = null,
    val location: LocationTelemetry? = null,
    val identity: VehicleIdentityTelemetry? = null,
    val contracts: List<VehicleContractTelemetry> = emptyList(),
    val cockpitUpdatedAt: Instant? = null,
    val fuelQuantity: Double? = null,
    val syncedAt: Instant? = null,
)

data class BatteryTelemetry(
    val levelPct: Int? = null,
    val autonomyKm: Double? = null,
    val temperatureC: Double? = null,
    val capacityKwh: Double? = null,
    val availableEnergyKwh: Double? = null,
    val plugStatus: Int? = null,
    val plugType: ObdPlugType? = null,
    val chargingStatusRaw: Double? = null,
    val chargingPowerKw: Double? = null,
    val chargingRemainingTimeMin: Int? = null,
    val chargingRemainingTimeEstimated: Boolean = false,
    val v2lStatusDisplay: Int? = null,
    val updatedAt: Instant? = null,
    val chargingStatusUpdatedAt: Instant? = null,
    val chargingRemainingUpdatedAt: Instant? = null,
)

data class EvSettingsTelemetry(
    val delegatedActivated: Boolean? = null,
    val chargeMode: String? = null,
    val chargeTimeStart: String? = null,
    val chargeDurationMin: Int? = null,
    val preconditioningTemperatureC: Double? = null,
    val preconditioningHeatedSteeringWheel: Boolean? = null,
    val preconditioningHeatedLeftSeat: Boolean? = null,
    val preconditioningHeatedRightSeat: Boolean? = null,
    val programs: List<EvProgramTelemetry> = emptyList(),
    val settingsUpdatedAt: Instant? = null,
    val socMinPct: Int? = null,
    val socTargetPct: Int? = null,
    val socLevelsUpdatedAt: Instant? = null,
)

data class EvProgramTelemetry(
    val activationStatus: Boolean? = null,
    val type: String? = null,
    val departureTime: String? = null,
    val monday: Boolean? = null,
    val tuesday: Boolean? = null,
    val wednesday: Boolean? = null,
    val thursday: Boolean? = null,
    val friday: Boolean? = null,
    val saturday: Boolean? = null,
    val sunday: Boolean? = null,
)

data class ClimateTelemetry(
    val status: HvacStatus = HvacStatus.UNKNOWN,
    val internalTemperatureC: Double? = null,
    val socThresholdPct: Double? = null,
    val updatedAt: Instant? = null,
)

data class LocationTelemetry(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val updatedAt: Instant? = null,
)

data class VehicleIdentityTelemetry(
    val vin: String? = null,
    val registrationNumber: String? = null,
    val registrationDate: String? = null,
    val firstRegistrationDate: String? = null,
    val manufacturingDate: String? = null,
    val deliveryDate: String? = null,
    val passToSalesDate: String? = null,
    val brand: String? = null,
    val model: String? = null,
    val modelCode: String? = null,
    val version: String? = null,
    val energy: String? = null,
    val energyCode: String? = null,
    val engineEnergyType: String? = null,
    val batteryType: String? = null,
    val battery: String? = null,
    val engineType: String? = null,
    val engineRatio: String? = null,
    val gearbox: String? = null,
    val bodyType: String? = null,
    val steeringSide: String? = null,
    val radioType: String? = null,
    val tcu: String? = null,
    val family: String? = null,
    val deliveryCountry: String? = null,
    val registrationCountry: String? = null,
    val geographicalDeliveryArea: String? = null,
    val yearsOfMaintenance: Int? = null,
    val connectivityTechnology: String? = null,
    val easyConnectStore: Boolean? = null,
    val electrical: Boolean? = null,
    val premiumSubscribed: Boolean? = null,
    val radioCode: String? = null,
    val vcd: String? = null,
)

data class VehicleContractTelemetry(
    val code: String? = null,
    val type: String? = null,
    val description: String? = null,
    val status: String? = null,
    val statusLabel: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val durationMonths: Int? = null,
    val connectivityType: String? = null,
    val manager: String? = null,
    val salesOption: String? = null,
    val price: String? = null,
    val currency: String? = null,
    val conditions: List<VehicleContractConditionTelemetry> = emptyList(),
)

data class VehicleContractConditionTelemetry(
    val startDate: String? = null,
    val endDate: String? = null,
    val mileageUnit: String? = null,
    val unlimitedMileage: Boolean? = null,
    val maximumMileageKm: Int? = null,
)

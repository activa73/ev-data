package com.activa73.evdata.data.telemetry.kamereon

import com.activa73.evdata.domain.model.BatteryTelemetry
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.ClimateTelemetry
import com.activa73.evdata.domain.model.EvProgramTelemetry
import com.activa73.evdata.domain.model.EvSettingsTelemetry
import com.activa73.evdata.domain.model.HvacStatus
import com.activa73.evdata.domain.model.LocationTelemetry
import com.activa73.evdata.domain.model.VehicleContractConditionTelemetry
import com.activa73.evdata.domain.model.VehicleContractTelemetry
import com.activa73.evdata.domain.model.VehicleIdentityTelemetry
import kotlinx.datetime.Instant

internal fun BatteryStatusResponse.toBatteryTelemetry(): BatteryTelemetry? =
    attributes?.let { attrs ->
        BatteryTelemetry(
            levelPct = attrs.batteryLevel?.takeIf { it in 1..100 },
            autonomyKm = attrs.batteryAutonomy,
            temperatureC = attrs.batteryTemperature,
            capacityKwh = attrs.batteryCapacity,
            availableEnergyKwh = attrs.batteryAvailableEnergy,
            plugStatus = attrs.plugStatus,
            chargingStatusRaw = attrs.chargingStatus,
            chargingPowerKw = attrs.chargingInstantaneousPower,
            chargingRemainingTimeMin = attrs.chargingRemainingTime,
            v2lStatusDisplay = attrs.v2lStatusDisplay,
            updatedAt = parseKamereonInstant(attrs.timestamp),
            chargingStatusUpdatedAt = parseKamereonInstant(attrs.chargingStatusLastUpdate),
            chargingRemainingUpdatedAt = parseKamereonInstant(attrs.chargingRemainingLastUpdate),
        )
    }

internal fun mapEvSettingsTelemetry(
    evSettings: EvSettingsResponse?,
    socLevels: EvSocLevelsResponse?,
): EvSettingsTelemetry? {
    if (evSettings == null && socLevels == null) return null
    return EvSettingsTelemetry(
        delegatedActivated = evSettings?.delegatedActivated,
        chargeMode = evSettings?.chargeModeRq,
        chargeTimeStart = evSettings?.chargeTimeStart,
        chargeDurationMin = evSettings?.chargeDuration,
        preconditioningTemperatureC = evSettings?.preconditioningTemperature,
        preconditioningHeatedSteeringWheel = evSettings?.preconditioningHeatedStrgWheel,
        preconditioningHeatedLeftSeat = evSettings?.preconditioningHeatedLeftSeat,
        preconditioningHeatedRightSeat = evSettings?.preconditioningHeatedRightSeat,
        programs = evSettings?.programs.orEmpty().map { program ->
            EvProgramTelemetry(
                activationStatus = program.programActivationStatus,
                type = program.programType,
                departureTime = program.programDepartureTime,
                monday = program.monday,
                tuesday = program.tuesday,
                wednesday = program.wednesday,
                thursday = program.thursday,
                friday = program.friday,
                saturday = program.saturday,
                sunday = program.sunday,
            )
        },
        settingsUpdatedAt = parseKamereonInstant(evSettings?.lastSettingsUpdateTimestamp),
        socMinPct = socLevels?.socMin,
        socTargetPct = socLevels?.socTarget,
        socLevelsUpdatedAt = parseKamereonInstant(socLevels?.lastEnergyUpdateTimestamp),
    )
}

internal fun HvacResponse.toClimateTelemetry(): ClimateTelemetry = ClimateTelemetry(
    status = mapHvacStatus(statusCode),
    internalTemperatureC = internalTemperatureC,
    socThresholdPct = socThresholdPct,
    updatedAt = parseKamereonInstant(updatedAtRaw),
)

internal fun LocationResponse.toLocationTelemetry(): LocationTelemetry = LocationTelemetry(
    latitude = latitude,
    longitude = longitude,
    updatedAt = parseKamereonInstant(updatedAtRaw),
)

internal fun VehicleDetailsDto.toIdentityTelemetry(): VehicleIdentityTelemetry =
    VehicleIdentityTelemetry(
        vin = vin,
        registrationNumber = registrationNumber,
        registrationDate = registrationDate,
        firstRegistrationDate = firstRegistrationDate,
        manufacturingDate = manufacturingDate,
        deliveryDate = deliveryDate,
        passToSalesDate = passToSalesDate,
        brand = brand?.label,
        model = model?.label,
        modelCode = model?.code,
        version = version?.code,
        energy = energy?.label,
        energyCode = energy?.code,
        engineEnergyType = engineEnergyType,
        batteryType = batteryType,
        battery = battery?.label ?: battery?.code,
        engineType = engineType,
        engineRatio = engineRatio,
        gearbox = gearbox?.label ?: gearbox?.code,
        bodyType = bodyType?.label ?: bodyType?.code,
        steeringSide = steeringSide?.label ?: steeringSide?.code,
        radioType = radioType?.label ?: radioType?.code,
        tcu = tcu?.label ?: tcu?.code,
        family = family?.label ?: family?.code,
        deliveryCountry = deliveryCountry?.label ?: deliveryCountry?.code,
        registrationCountry = registrationCountry?.label ?: registrationCountry?.code,
        geographicalDeliveryArea = geographicalDeliveryArea?.label
            ?: geographicalDeliveryArea?.code,
        yearsOfMaintenance = yearsOfMaintenance,
        connectivityTechnology = connectivityTechnology,
        easyConnectStore = easyConnectStore,
        electrical = electrical,
        premiumSubscribed = premiumSubscribed,
        radioCode = radioCode,
        vcd = vcd,
    )

internal fun VehicleDetailsDto.withVehicleSummaryFallback(
    summary: VehicleDetailsDto?,
): VehicleDetailsDto {
    if (summary == null) return this
    return copy(
        connectivityTechnology = connectivityTechnology ?: summary.connectivityTechnology,
        easyConnectStore = easyConnectStore ?: summary.easyConnectStore,
        electrical = electrical ?: summary.electrical,
    )
}

internal fun List<VehicleContractDto>.toContractsTelemetry(): List<VehicleContractTelemetry> =
    map { contract ->
        VehicleContractTelemetry(
            code = contract.code,
            type = contract.type,
            description = contract.description,
            status = contract.status,
            statusLabel = contract.statusLabel,
            startDate = contract.startDate,
            endDate = contract.endDate,
            durationMonths = contract.durationMonths,
            connectivityType = contract.connectivityType,
            manager = contract.manager,
            salesOption = contract.salesOption,
            price = contract.price,
            currency = contract.currency,
            conditions = contract.conditions.orEmpty().map { condition ->
                VehicleContractConditionTelemetry(
                    startDate = condition.startDate,
                    endDate = condition.endDate,
                    mileageUnit = condition.mileageUnit,
                    unlimitedMileage = condition.unlimitedMileage,
                    maximumMileageKm = condition.maximumMileage,
                )
            },
        )
    }

internal fun mapChargingStatus(code: Double?): ChargingStatus = when (code) {
    1.0 -> ChargingStatus.CHARGING
    0.2 -> ChargingStatus.COMPLETE
    0.0, 0.1, 0.3, 0.4 -> ChargingStatus.IDLE
    else -> ChargingStatus.UNKNOWN
}

internal fun mapHvacStatus(code: String?): HvacStatus = when (code?.uppercase()) {
    "ON" -> HvacStatus.ON
    "OFF" -> HvacStatus.OFF
    else -> HvacStatus.UNKNOWN
}

internal fun parseKamereonInstant(raw: String?): Instant? =
    raw?.takeIf { it.isNotBlank() }?.let { value ->
        runCatching { Instant.parse(value) }.getOrNull()
    }

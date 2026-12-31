package com.activa73.evdata.data.backup

import com.activa73.evdata.data.local.entity.ChargeEntity
import com.activa73.evdata.data.local.entity.ChargeSampleEntity
import com.activa73.evdata.data.local.entity.ChargingPlaceEntity
import com.activa73.evdata.data.local.entity.TripEntity
import com.activa73.evdata.data.local.entity.TripPointEntity
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import kotlinx.datetime.Instant

internal fun TripEntity.toBackup(points: List<TripPointEntity>): BackupTrip = BackupTrip(
    id = id,
    vehicleProfileId = vehicleProfileId,
    vehicleProfileName = vehicleProfileName,
    batteryCapacityKwh = batteryCapacityKwh,
    startTime = startTime.toString(),
    endTime = endTime?.toString(),
    distanceKm = distanceKm,
    durationSec = durationSec,
    avgSpeedKmh = avgSpeedKmh,
    maxSpeedKmh = maxSpeedKmh,
    elevationGainM = elevationGainM,
    elevationLossM = elevationLossM,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    energyConsumedKwh = energyConsumedKwh,
    regeneratedKwh = regeneratedKwh,
    avgBatteryTemperatureC = avgBatteryTemperatureC,
    avgCabinTemperatureC = avgCabinTemperatureC,
    consumptionKwh100Km = consumptionKwh100Km,
    estimatedCostEur = estimatedCostEur,
    ecoScore = ecoScore,
    category = category,
    createdAt = createdAt.toString(),
    driverLabel = driverLabel,
    updatedAt = updatedAt.toString(),
    deletedAt = deletedAt?.toString(),
    duplicateOf = duplicateOf,
    telemetrySource = telemetrySource,
    points = points.sortedBy { it.sequence }.map { it.toBackup() },
)

internal fun TripPointEntity.toBackup(): BackupPoint = BackupPoint(
    sequence = sequence,
    latitude = latitude,
    longitude = longitude,
    speedKmh = speedKmh,
    altitudeMeters = altitudeMeters,
    powerKw = powerKw,
    timestamp = timestamp.toString(),
)

internal fun BackupTrip.toEntity(): TripEntity = TripEntity(
    id = requireText(id, "id trajet"),
    vehicleProfileId = vehicleProfileId,
    vehicleProfileName = vehicleProfileName,
    batteryCapacityKwh = batteryCapacityKwh,
    startTime = requireInstant(startTime, "startTime trajet"),
    endTime = optionalInstant(endTime, "endTime trajet"),
    distanceKm = distanceKm,
    durationSec = durationSec,
    avgSpeedKmh = avgSpeedKmh,
    maxSpeedKmh = maxSpeedKmh,
    elevationGainM = elevationGainM,
    elevationLossM = elevationLossM,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    energyConsumedKwh = energyConsumedKwh,
    regeneratedKwh = regeneratedKwh,
    avgBatteryTemperatureC = avgBatteryTemperatureC,
    avgCabinTemperatureC = avgCabinTemperatureC,
    consumptionKwh100Km = consumptionKwh100Km,
    estimatedCostEur = estimatedCostEur,
    ecoScore = ecoScore,
    category = category,
    isSynced = false,
    createdAt = requireInstant(createdAt, "createdAt trajet"),
    driverLabel = driverLabel,
    updatedAt = requireInstant(updatedAt, "updatedAt trajet"),
    deletedAt = optionalInstant(deletedAt, "deletedAt trajet"),
    duplicateOf = duplicateOf,
    telemetrySource = telemetrySource,
)

internal fun BackupTrip.toPointEntities(): List<TripPointEntity> =
    points.sortedBy { it.sequence }.map { point ->
        TripPointEntity(
            tripId = id,
            sequence = point.sequence,
            latitude = point.latitude,
            longitude = point.longitude,
            speedKmh = point.speedKmh,
            altitudeMeters = point.altitudeMeters,
            powerKw = point.powerKw,
            timestamp = requireInstant(point.timestamp, "timestamp point GPS"),
        )
    }

internal fun ChargeEntity.toBackup(): BackupCharge = BackupCharge(
    id = id,
    vehicleProfileId = vehicleProfileId,
    vehicleProfileName = vehicleProfileName,
    batteryCapacityKwh = batteryCapacityKwh,
    startTime = startTime.toString(),
    endTime = endTime?.toString(),
    locationType = locationType.name,
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    energyAddedKwh = energyAddedKwh,
    avgPowerKw = avgPowerKw,
    costEur = costEur,
    createdAt = createdAt.toString(),
    driverLabel = driverLabel,
    updatedAt = updatedAt.toString(),
    deletedAt = deletedAt?.toString(),
    duplicateOf = duplicateOf,
)

internal fun BackupCharge.toEntity(): ChargeEntity = ChargeEntity(
    id = requireText(id, "id recharge"),
    vehicleProfileId = vehicleProfileId,
    vehicleProfileName = vehicleProfileName,
    batteryCapacityKwh = batteryCapacityKwh,
    startTime = requireInstant(startTime, "startTime recharge"),
    endTime = optionalInstant(endTime, "endTime recharge"),
    locationType = parseEnum(locationType, "locationType recharge", ChargeLocation.EXTERIEUR),
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    energyAddedKwh = energyAddedKwh,
    avgPowerKw = avgPowerKw,
    costEur = costEur,
    isSynced = false,
    createdAt = requireInstant(createdAt, "createdAt recharge"),
    driverLabel = driverLabel,
    updatedAt = requireInstant(updatedAt, "updatedAt recharge"),
    deletedAt = optionalInstant(deletedAt, "deletedAt recharge"),
    duplicateOf = duplicateOf,
)

internal fun ChargeSampleEntity.toBackup(): BackupChargeSample = BackupChargeSample(
    chargeId = chargeId,
    timestamp = timestamp.toString(),
    batteryPct = batteryPct,
    powerKw = powerKw,
)

internal fun BackupChargeSample.toEntity(): ChargeSampleEntity = ChargeSampleEntity(
    chargeId = requireText(chargeId, "chargeId point de charge"),
    timestamp = requireInstant(timestamp, "timestamp point de charge"),
    batteryPct = batteryPct,
    powerKw = powerKw,
    isSynced = false,
)

internal fun ChargingPlaceEntity.toBackup(): BackupChargingPlace = BackupChargingPlace(
    id = id,
    name = name,
    latitude = latitude,
    longitude = longitude,
    locationType = locationType.name,
    createdAt = createdAt.toString(),
)

internal fun BackupChargingPlace.toEntity(): ChargingPlaceEntity = ChargingPlaceEntity(
    id = requireText(id, "id lieu de charge"),
    name = name,
    latitude = latitude,
    longitude = longitude,
    locationType = parseEnum(locationType, "locationType lieu", ChargeLocation.EXTERIEUR),
    createdAt = requireInstant(createdAt, "createdAt lieu"),
)

internal fun UserSettings.toBackup(): BackupSettings = BackupSettings(
    activeProfile = activeProfile,
    telemetrySource = telemetrySource.name,
    bluetoothMacAddress = bluetoothMacAddress,
    tariffType = tariffType.name,
    tariffStandardEurPerKwh = tariffStandardEurPerKwh,
    tariffHcEurPerKwh = tariffHcEurPerKwh,
    tariffHpEurPerKwh = tariffHpEurPerKwh,
    hcRanges = hcRanges,
    thermalConsumptionL100 = thermalConsumptionL100,
    thermalFuelEurPerL = thermalFuelEurPerL,
    idleTimeoutMin = idleTimeoutMin,
    interfaceColor = interfaceColor.name,
    driverName = driverName,
    notifyChargeComplete = notifyChargeComplete,
    notifyLowBattery = notifyLowBattery,
    lowBatteryThresholdPct = lowBatteryThresholdPct,
    notifyPlugReminder = notifyPlugReminder,
    plugReminderHour = plugReminderHour,
    plugReminderMinute = plugReminderMinute,
    homeLatitude = homeLatitude,
    homeLongitude = homeLongitude,
    obdEnabled = obdEnabled,
    obdDeviceMacAddress = obdDeviceMacAddress,
)

internal fun BackupSettings.toUserSettings(): UserSettings = UserSettings(
    activeProfile = activeProfile,
    telemetrySource = parseEnum(telemetrySource, "telemetrySource", TelemetrySource.KAMEREON),
    bluetoothMacAddress = bluetoothMacAddress,
    tariffType = parseEnum(tariffType, "tariffType", ElectricityTariffType.HP_HC),
    tariffStandardEurPerKwh = tariffStandardEurPerKwh,
    tariffHcEurPerKwh = tariffHcEurPerKwh,
    tariffHpEurPerKwh = tariffHpEurPerKwh,
    hcRanges = hcRanges,
    thermalConsumptionL100 = thermalConsumptionL100,
    thermalFuelEurPerL = thermalFuelEurPerL,
    idleTimeoutMin = idleTimeoutMin.coerceAtLeast(1L),
    interfaceColor = parseEnum(interfaceColor, "interfaceColor", InterfaceColor.DEFAULT),
    driverName = driverName,
    notifyChargeComplete = notifyChargeComplete,
    notifyLowBattery = notifyLowBattery,
    lowBatteryThresholdPct = lowBatteryThresholdPct.coerceIn(1, 100),
    notifyPlugReminder = notifyPlugReminder,
    plugReminderHour = plugReminderHour.coerceIn(0, 23),
    plugReminderMinute = plugReminderMinute.coerceIn(0, 59),
    homeLatitude = homeLatitude,
    homeLongitude = homeLongitude,
    obdEnabled = obdEnabled,
    obdDeviceMacAddress = obdDeviceMacAddress?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
)

private fun requireText(value: String, field: String): String =
    value.trim().takeIf { it.isNotEmpty() } ?: throw BackupFormatException("Champ $field manquant")

private fun requireInstant(value: String, field: String): Instant =
    runCatching { Instant.parse(value) }.getOrElse {
        throw BackupFormatException("Date invalide pour $field")
    }

private fun optionalInstant(value: String?, field: String): Instant? =
    value?.let { requireInstant(it, field) }

private inline fun <reified T : Enum<T>> parseEnum(
    value: String,
    field: String,
    fallback: T,
): T = runCatching { enumValueOf<T>(value) }.getOrElse {
    if (value.isBlank()) fallback else throw BackupFormatException("Valeur invalide pour $field : $value")
}

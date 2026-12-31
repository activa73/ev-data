package com.activa73.evdata.data.mapper

import com.activa73.evdata.data.local.entity.ChargeEntity
import com.activa73.evdata.data.local.entity.ChargeSampleEntity
import com.activa73.evdata.data.local.entity.ChargingPlaceEntity
import com.activa73.evdata.data.local.entity.TripEntity
import com.activa73.evdata.data.local.entity.TripPointEntity
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.domain.model.ChargingPlace
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.model.TripSummary

/** Mapping explicite Entity -> Domain : la couche Room ne fuite pas dans le domaine. */

fun TripEntity.toSummary() = TripSummary(
    id = id,
    vehicleProfileId = vehicleProfileId,
    vehicleProfileName = vehicleProfileName,
    batteryCapacityKwh = batteryCapacityKwh,
    startTime = startTime,
    endTime = endTime,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    category = category,
    isSynced = isSynced,
    createdAt = createdAt,
    driverLabel = driverLabel,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    duplicateOf = duplicateOf,
    telemetrySource = telemetrySource?.let { raw ->
        runCatching { TelemetrySource.valueOf(raw) }.getOrNull()
    },
)

fun TripEntity.toMetrics() = TripMetrics(
    distanceKm = distanceKm,
    durationSec = durationSec,
    avgSpeedKmh = avgSpeedKmh,
    maxSpeedKmh = maxSpeedKmh,
    elevationGainM = elevationGainM,
    elevationLossM = elevationLossM,
    energyConsumedKwh = energyConsumedKwh,
    regeneratedKwh = regeneratedKwh,
    avgBatteryTemperatureC = avgBatteryTemperatureC,
    avgCabinTemperatureC = avgCabinTemperatureC,
    consumptionKwh100Km = consumptionKwh100Km,
    estimatedCostEur = estimatedCostEur,
    ecoScore = ecoScore,
)

fun TripPointEntity.toDomain() = TripPoint(
    sequence = sequence,
    latitude = latitude,
    longitude = longitude,
    speedKmh = speedKmh,
    altitudeMeters = altitudeMeters,
    powerKw = powerKw,
    timestamp = timestamp,
)

/** Mapping Domain -> Entity : l'historique garde son snapshot de profil et isSynced. */
fun Trip.toEntity() = TripEntity(
    id = summary.id,
    vehicleProfileId = summary.vehicleProfileId,
    vehicleProfileName = summary.vehicleProfileName,
    batteryCapacityKwh = summary.batteryCapacityKwh,
    startTime = summary.startTime,
    endTime = summary.endTime,
    distanceKm = metrics.distanceKm,
    durationSec = metrics.durationSec,
    avgSpeedKmh = metrics.avgSpeedKmh,
    maxSpeedKmh = metrics.maxSpeedKmh,
    elevationGainM = metrics.elevationGainM,
    elevationLossM = metrics.elevationLossM,
    startBatteryPct = summary.startBatteryPct,
    endBatteryPct = summary.endBatteryPct,
    energyConsumedKwh = metrics.energyConsumedKwh,
    regeneratedKwh = metrics.regeneratedKwh,
    avgBatteryTemperatureC = metrics.avgBatteryTemperatureC,
    avgCabinTemperatureC = metrics.avgCabinTemperatureC,
    consumptionKwh100Km = metrics.consumptionKwh100Km,
    estimatedCostEur = metrics.estimatedCostEur,
    ecoScore = metrics.ecoScore,
    category = summary.category,
    isSynced = summary.isSynced,
    createdAt = summary.createdAt,
    driverLabel = summary.driverLabel,
    updatedAt = summary.updatedAt,
    deletedAt = summary.deletedAt,
    duplicateOf = summary.duplicateOf,
    telemetrySource = summary.telemetrySource?.name,
)

fun TripPoint.toEntity(tripId: String) = TripPointEntity(
    tripId = tripId,
    sequence = sequence,
    latitude = latitude,
    longitude = longitude,
    speedKmh = speedKmh,
    altitudeMeters = altitudeMeters,
    powerKw = powerKw,
    timestamp = timestamp,
)

fun ChargeEntity.toDomain() = Charge(
    id = id,
    vehicleProfileId = vehicleProfileId,
    vehicleProfileName = vehicleProfileName,
    batteryCapacityKwh = batteryCapacityKwh,
    startTime = startTime,
    endTime = endTime,
    locationType = locationType,
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    energyAddedKwh = energyAddedKwh,
    avgPowerKw = avgPowerKw,
    costEur = costEur,
    isSynced = isSynced,
    createdAt = createdAt,
    driverLabel = driverLabel,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    duplicateOf = duplicateOf,
)

fun Charge.toEntity() = ChargeEntity(
    id = id,
    vehicleProfileId = vehicleProfileId,
    vehicleProfileName = vehicleProfileName,
    batteryCapacityKwh = batteryCapacityKwh,
    startTime = startTime,
    endTime = endTime,
    locationType = locationType,
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    energyAddedKwh = energyAddedKwh,
    avgPowerKw = avgPowerKw,
    costEur = costEur,
    isSynced = isSynced,
    createdAt = createdAt,
    driverLabel = driverLabel,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    duplicateOf = duplicateOf,
)

fun ChargingPlaceEntity.toDomain() = ChargingPlace(
    id = id,
    name = name,
    latitude = latitude,
    longitude = longitude,
    locationType = locationType,
    createdAt = createdAt,
)

fun ChargingPlace.toEntity() = ChargingPlaceEntity(
    id = id,
    name = name,
    latitude = latitude,
    longitude = longitude,
    locationType = locationType,
    createdAt = createdAt,
)

fun ChargeSampleEntity.toDomain() = ChargeSample(
    chargeId = chargeId,
    timestamp = timestamp,
    batteryPct = batteryPct,
    powerKw = powerKw,
)

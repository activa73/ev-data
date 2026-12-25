package com.activa73.evdata.data.remote.supabase.dto

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.domain.model.Trip

fun Trip.toTripDto(userId: String) = TripDto(
    id = summary.id,
    userId = userId,
    vehicleProfileName = summary.vehicleProfileName,
    batteryCapacityKwh = summary.batteryCapacityKwh,
    startTime = summary.startTime.toString(),
    endTime = summary.endTime?.toString(),
    startAddress = null,
    endAddress = null,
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
    consumptionKwh100Km = metrics.consumptionKwh100Km,
    estimatedCostEur = metrics.estimatedCostEur,
    ecoScore = metrics.ecoScore,
    category = summary.category,
    createdAt = summary.createdAt.toString(),
    driverLabel = summary.driverLabel,
    updatedAt = summary.updatedAt.toString(),
    deletedAt = summary.deletedAt?.toString(),
    duplicateOf = summary.duplicateOf,
)

fun Trip.toRouteDto(userId: String) = TripRouteDto(
    tripId = summary.id,
    userId = userId,
    points = points.map { RoutePointDto.from(it) },
)

fun Charge.toChargeDto(userId: String) = ChargeDto(
    id = id,
    userId = userId,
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

fun ChargeSample.toChargeSampleDto(userId: String) = ChargeSampleDto(
    chargeId = chargeId,
    userId = userId,
    sampledAt = timestamp.toString(),
    batteryPct = batteryPct,
    powerKw = powerKw,
)

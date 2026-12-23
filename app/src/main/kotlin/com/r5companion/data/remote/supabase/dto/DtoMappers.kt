package com.r5companion.data.remote.supabase.dto

import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.Trip

fun Trip.toTripDto(userId: String) = TripDto(
    id = summary.id,
    userId = userId,
    vehicleProfileName = summary.vehicleProfileName,
    batteryCapacityKwh = summary.batteryCapacityKwh,
    startTime = summary.startTime.toString(),
    endTime = summary.endTime?.toString(),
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
    locationName = locationName ?: locationType.name,
    latitude = latitude,
    longitude = longitude,
    startBatteryPct = startBatteryPct,
    endBatteryPct = endBatteryPct,
    energyAddedKwh = energyAddedKwh,
    avgPowerKw = avgPowerKw,
    costEur = costEur,
    createdAt = createdAt.toString(),
)

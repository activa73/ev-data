package com.activa73.evdata.data.remote.supabase.dto

import com.activa73.evdata.data.local.entity.ChargeEntity
import com.activa73.evdata.data.local.entity.ChargeSampleEntity
import com.activa73.evdata.data.local.entity.TripEntity
import com.activa73.evdata.data.local.entity.TripPointEntity
import com.activa73.evdata.domain.model.ChargeLocation
import kotlinx.datetime.Instant
import java.time.OffsetDateTime

/** Convertit un horodatage Supabase (ISO-8601 avec Z ou offset) en Instant kotlinx. */
internal fun parseRemoteInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw) }.getOrNull()
        ?: runCatching {
            val odt = OffsetDateTime.parse(raw)
            Instant.fromEpochMilliseconds(odt.toInstant().toEpochMilli())
        }.getOrNull()
}

internal fun chargeLocationFromName(name: String?): ChargeLocation = when {
    name.equals("DOMICILE", ignoreCase = true) -> ChargeLocation.DOMICILE
    name.equals("TRAVAIL", ignoreCase = true) -> ChargeLocation.TRAVAIL
    else -> ChargeLocation.EXTERIEUR
}

internal fun TripDto.toEntity(existing: TripEntity?): TripEntity? {
    val start = parseRemoteInstant(startTime) ?: return null
    val created = parseRemoteInstant(createdAt) ?: start
    val updated = parseRemoteInstant(updatedAt) ?: created
    return TripEntity(
        id = id,
        vehicleProfileId = existing?.vehicleProfileId.orEmpty(),
        vehicleProfileName = vehicleProfileName,
        batteryCapacityKwh = batteryCapacityKwh,
        startTime = start,
        endTime = parseRemoteInstant(endTime),
        distanceKm = distanceKm ?: 0.0,
        durationSec = durationSec ?: 0L,
        avgSpeedKmh = avgSpeedKmh ?: 0.0,
        maxSpeedKmh = maxSpeedKmh ?: 0.0,
        elevationGainM = elevationGainM ?: 0.0,
        elevationLossM = elevationLossM ?: 0.0,
        startBatteryPct = startBatteryPct,
        endBatteryPct = endBatteryPct,
        energyConsumedKwh = energyConsumedKwh ?: 0.0,
        regeneratedKwh = regeneratedKwh ?: 0.0,
        consumptionKwh100Km = consumptionKwh100Km,
        estimatedCostEur = estimatedCostEur,
        ecoScore = ecoScore,
        category = category,
        isSynced = true,
        createdAt = created,
        driverLabel = driverLabel,
        updatedAt = updated,
        deletedAt = parseRemoteInstant(deletedAt),
        duplicateOf = duplicateOf,
        telemetrySource = existing?.telemetrySource,
    )
}

internal fun ChargeDto.toEntity(existing: ChargeEntity?): ChargeEntity? {
    val start = parseRemoteInstant(startTime) ?: return null
    val created = parseRemoteInstant(createdAt) ?: start
    val updated = parseRemoteInstant(updatedAt) ?: created
    val parsedType = this.locationType
        ?.let { raw -> runCatching { ChargeLocation.valueOf(raw) }.getOrNull() }
        ?: chargeLocationFromName(locationName)
    return ChargeEntity(
        id = id,
        vehicleProfileId = existing?.vehicleProfileId.orEmpty(),
        vehicleProfileName = vehicleProfileName,
        batteryCapacityKwh = batteryCapacityKwh,
        startTime = start,
        endTime = parseRemoteInstant(endTime),
        locationType = parsedType,
        locationName = locationName,
        latitude = latitude,
        longitude = longitude,
        startBatteryPct = startBatteryPct,
        endBatteryPct = endBatteryPct,
        energyAddedKwh = energyAddedKwh,
        avgPowerKw = avgPowerKw,
        costEur = costEur,
        isSynced = true,
        createdAt = created,
        driverLabel = driverLabel,
        updatedAt = updated,
        deletedAt = parseRemoteInstant(deletedAt),
        duplicateOf = duplicateOf,
    )
}

internal fun TripRouteDto.toPointEntities(): List<TripPointEntity> =
    points.mapIndexed { index, point ->
        TripPointEntity(
            tripId = tripId,
            sequence = index,
            latitude = point[0],
            longitude = point[1],
            altitudeMeters = point[2],
            speedKmh = point[3],
            powerKw = point[4],
            timestamp = Instant.fromEpochMilliseconds((point[5] * 1_000.0).toLong()),
        )
    }

internal fun ChargeSampleDto.toEntity(): ChargeSampleEntity? {
    val sampled = parseRemoteInstant(sampledAt) ?: return null
    return ChargeSampleEntity(
        chargeId = chargeId,
        timestamp = sampled,
        batteryPct = batteryPct,
        powerKw = powerKw,
        isSynced = true,
    )
}

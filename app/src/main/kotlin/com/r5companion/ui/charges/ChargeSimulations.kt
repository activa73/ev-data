package com.r5companion.ui.charges

import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.VehicleSpecs
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Trois recharges fictives uniquement destinées à l'aperçu de l'interface. */
internal fun buildSimulatedCharges(
    specs: VehicleSpecs,
    now: Instant = Clock.System.now(),
): List<Charge> {
    val zone = ZoneId.systemDefault()
    val today = java.time.Instant.ofEpochMilli(now.toEpochMilliseconds())
        .atZone(zone)
        .toLocalDate()

    fun at(daysAgo: Long, hour: Int, minute: Int): Instant =
        Instant.fromEpochMilliseconds(
            today.minusDays(daysAgo)
                .atTime(hour, minute)
                .atZone(zone)
                .toInstant()
                .toEpochMilli(),
        )

    fun simulated(
        id: String,
        startTime: Instant,
        endTime: Instant,
        locationType: ChargeLocation,
        locationName: String,
        latitude: Double?,
        longitude: Double?,
        startBatteryPct: Int,
        endBatteryPct: Int,
        avgPowerKw: Double,
        costEur: Double,
    ): Charge = Charge(
        id = id,
        vehicleProfileId = specs.id,
        vehicleProfileName = specs.name,
        batteryCapacityKwh = specs.batteryCapacityKwh,
        startTime = startTime,
        endTime = endTime,
        locationType = locationType,
        locationName = locationName,
        latitude = latitude,
        longitude = longitude,
        startBatteryPct = startBatteryPct,
        endBatteryPct = endBatteryPct,
        energyAddedKwh = (endBatteryPct - startBatteryPct) / 100.0 * specs.batteryCapacityKwh,
        avgPowerKw = avgPowerKw,
        costEur = costEur,
        isSynced = false,
        createdAt = startTime,
    )

    return listOf(
        simulated(
            id = "simulation-domicile",
            startTime = at(daysAgo = 2, hour = 21, minute = 15),
            endTime = at(daysAgo = 1, hour = 5, minute = 40),
            locationType = ChargeLocation.DOMICILE,
            locationName = "Domicile",
            latitude = 45.9919,
            longitude = 5.9514,
            startBatteryPct = 28,
            endBatteryPct = 82,
            avgPowerKw = 7.4,
            costEur = 4.78,
        ),
        simulated(
            id = "simulation-travail",
            startTime = at(daysAgo = 3, hour = 9, minute = 10),
            endTime = at(daysAgo = 3, hour = 12, minute = 25),
            locationType = ChargeLocation.TRAVAIL,
            locationName = "Parking entreprise",
            latitude = 45.7640,
            longitude = 4.8357,
            startBatteryPct = 42,
            endBatteryPct = 76,
            avgPowerKw = 11.0,
            costEur = 4.77,
        ),
        simulated(
            id = "simulation-exterieur",
            startTime = at(daysAgo = 4, hour = 14, minute = 5),
            endTime = at(daysAgo = 4, hour = 14, minute = 42),
            locationType = ChargeLocation.EXTERIEUR,
            locationName = "Borne rapide A7",
            latitude = 45.7238,
            longitude = 4.9120,
            startBatteryPct = 15,
            endBatteryPct = 78,
            avgPowerKw = 46.0,
            costEur = 19.66,
        ),
    )
}

package com.activa73.evdata.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

enum class ChargeLocation { DOMICILE, TRAVAIL, EXTERIEUR }

data class Charge(
    val id: String,
    val vehicleProfileId: String,
    val vehicleProfileName: String,
    val batteryCapacityKwh: Double,
    val startTime: Instant,
    val endTime: Instant? = null,
    val locationType: ChargeLocation = ChargeLocation.EXTERIEUR,
    val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val startBatteryPct: Int? = null,
    val endBatteryPct: Int? = null,
    val energyAddedKwh: Double? = null,
    val avgPowerKw: Double? = null,
    val costEur: Double? = null,
    val isSynced: Boolean = false,
    val createdAt: Instant = Clock.System.now(),
    val driverLabel: String? = null,
    val updatedAt: Instant = createdAt,
    val deletedAt: Instant? = null,
    val duplicateOf: String? = null,
)

fun Charge.isHomeCharge(): Boolean =
    locationType == ChargeLocation.DOMICILE ||
        locationName?.trim()?.equals("DOMICILE", ignoreCase = true) == true

package com.activa73.evdata.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/** Lieu de recharge détecté automatiquement à partir du GPS au début d'une charge. */
data class ChargingPlace(
    val id: String,
    val name: String? = null,
    val latitude: Double,
    val longitude: Double,
    val locationType: ChargeLocation = ChargeLocation.EXTERIEUR,
    val createdAt: Instant = Clock.System.now(),
)

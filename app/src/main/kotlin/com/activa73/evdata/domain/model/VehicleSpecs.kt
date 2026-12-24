package com.activa73.evdata.domain.model

import kotlinx.serialization.Serializable

enum class VehicleProfilePreset { R5_40_KWH, R5_52_KWH, CUSTOM }

/**
 * Profil physique/énergétique d'un véhicule.
 * Aucune valeur n'est figée dans la logique métier : tout provient du DataStore.
 */
@Serializable
data class VehicleSpecs(
    val id: String,
    val name: String,
    val preset: VehicleProfilePreset,
    val batteryCapacityKwh: Double,
    val massKg: Double,
    val frontalAreaDrag: Double,
    val rollingResistance: Double,
    val maxTractionPowerKw: Double,
    val maxRegenPowerKw: Double,
    val tractionEfficiency: Double = 0.90,
    val regenEfficiency: Double = 0.70,
    val motorization: VehicleMotorization? = null,
    val finish: VehicleFinish? = null,
)

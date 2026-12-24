package com.activa73.evdata.data.datastore

import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs

/** Catalogue indicatif : valeurs de configuration, jamais utilisées en dur dans les calculs. */
object VehicleProfilePresets {
    val R5_40 = VehicleSpecs(
        id = "r5-40",
        name = "R5 40 kWh",
        preset = VehicleProfilePreset.R5_40_KWH,
        batteryCapacityKwh = 40.0,
        massKg = 1425.0,
        frontalAreaDrag = 0.68,
        rollingResistance = 0.011,
        maxTractionPowerKw = 90.0,
        maxRegenPowerKw = -55.0,
    )

    val R5_52 = VehicleSpecs(
        id = "r5-52",
        name = "R5 52 kWh",
        preset = VehicleProfilePreset.R5_52_KWH,
        batteryCapacityKwh = 52.0,
        massKg = 1525.0,
        frontalAreaDrag = 0.68,
        rollingResistance = 0.011,
        maxTractionPowerKw = 110.0,
        maxRegenPowerKw = -65.0,
    )

    val ALL = listOf(R5_40, R5_52)

    fun default(): VehicleSpecs = R5_52

    fun find(id: String?): VehicleSpecs = ALL.firstOrNull { it.id == id } ?: default()
}

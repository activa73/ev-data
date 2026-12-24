package com.activa73.evdata.domain.model

import kotlin.math.abs

enum class VehicleMotorization(
    val label: String,
    val maxTractionPowerKw: Double,
    val maxRegenPowerKw: Double,
    val battery: VehicleBattery,
) {
    P70("70 kW (95 ch)", 70.0, -45.0, VehicleBattery.KWH_40),
    P90("90 kW (120 ch)", 90.0, -55.0, VehicleBattery.KWH_40),
    P110("110 kW (150 ch)", 110.0, -65.0, VehicleBattery.KWH_52),
}

enum class VehicleBattery(
    val label: String,
    val capacityKwh: Double,
    val baseMassKg: Double,
) {
    KWH_40("40 kWh (Urban Range)", 40.0, 1_350.0),
    KWH_52("52 kWh (Comfort Range)", 52.0, 1_450.0),
}

enum class VehicleFinish(val label: String, val extraMassKg: Double) {
    EVOLUTION("Evolution", 0.0),
    TECHNO("Techno", 30.0),
    ICONIC("Iconic", 55.0),
    ROLAND_GARROS("Roland-Garros", 65.0),
}

/** Catalogue de construction des profils prédéfinis (masse ajustée automatiquement). */
object VehicleVariants {
    const val DRIVER_MASS_KG = 75.0
    const val FRONTAL_AREA_DRAG = 0.68
    const val ROLLING_RESISTANCE = 0.011

    fun massKg(battery: VehicleBattery, finish: VehicleFinish): Double =
        battery.baseMassKg + DRIVER_MASS_KG + finish.extraMassKg

    fun build(
        motorization: VehicleMotorization,
        finish: VehicleFinish,
        tractionEfficiency: Double = 0.90,
        regenEfficiency: Double = 0.70,
    ): VehicleSpecs {
        val battery = motorization.battery
        return VehicleSpecs(
            id = "r5-${battery.capacityKwh.toInt()}-${motorization.name.lowercase()}-${finish.name.lowercase()}",
            name = "R5 ${battery.capacityKwh.toInt()} kWh ${finish.label}",
            preset = VehicleProfilePreset.CUSTOM,
            batteryCapacityKwh = battery.capacityKwh,
            massKg = massKg(battery, finish),
            frontalAreaDrag = FRONTAL_AREA_DRAG,
            rollingResistance = ROLLING_RESISTANCE,
            maxTractionPowerKw = motorization.maxTractionPowerKw,
            maxRegenPowerKw = motorization.maxRegenPowerKw,
            tractionEfficiency = tractionEfficiency,
            regenEfficiency = regenEfficiency,
            motorization = motorization,
            finish = finish,
        )
    }

    fun inferMotorization(specs: VehicleSpecs): VehicleMotorization =
        specs.motorization ?: VehicleMotorization.entries.minByOrNull {
            abs(it.maxTractionPowerKw - specs.maxTractionPowerKw)
        } ?: VehicleMotorization.P110

    fun inferBattery(specs: VehicleSpecs): VehicleBattery =
        VehicleBattery.entries.minByOrNull {
            abs(it.capacityKwh - specs.batteryCapacityKwh)
        } ?: VehicleBattery.KWH_52

    fun inferFinish(specs: VehicleSpecs): VehicleFinish =
        specs.finish ?: VehicleFinish.EVOLUTION

    /** Motorisation compatible avec la batterie choisie (70/90 kW -> 40 kWh, 110 kW -> 52 kWh). */
    fun compatibleMotorization(current: VehicleMotorization, battery: VehicleBattery): VehicleMotorization =
        when {
            current.battery == battery -> current
            battery == VehicleBattery.KWH_40 ->
                if (current == VehicleMotorization.P70) VehicleMotorization.P70 else VehicleMotorization.P90
            else -> VehicleMotorization.P110
        }
}

package com.activa73.evdata.domain.model

import kotlinx.datetime.Instant

/** État d'éveil du superviseur `DA` (`DA 012C`). */
enum class ObdWakeState { ASLEEP, AWAKE, READY, UNKNOWN }

/** Type de prise branchée (`DA 305A`). */
enum class ObdPlugType { NONE, AC, DC, UNKNOWN }

/**
 * Télémétrie OBD2 lue en lecture seule (UDS 0x22) sur Renault 5 E-Tech 26b.
 * Tous les champs sont nullables : une lecture absente ou rejetée reste `null`.
 *
 * Convention de signe :
 * - [packCurrentA] et [packPowerKw] positifs en décharge (négatifs en charge) ;
 * - [chargingPowerKw] positif dans la batterie pendant une recharge.
 */
data class ObdTelemetry(
    val updatedAt: Instant,
    val wakeState: ObdWakeState = ObdWakeState.UNKNOWN,
    val socUserPct: Double? = null,
    val socRealPct: Double? = null,
    /** Loi expérimentale upstream, à valider sur la 26b. */
    val socDisplayPct: Int? = null,
    val packVoltageV: Double? = null,
    val packCurrentA: Double? = null,
    val packPowerKw: Double? = null,
    val cellMinV: Double? = null,
    val cellMaxV: Double? = null,
    val cellDeltaV: Double? = null,
    val batteryAvgTempC: Double? = null,
    val batteryMinTempC: Double? = null,
    val batteryMaxTempC: Double? = null,
    val coolantTempC: Double? = null,
    val twelveVoltV: Double? = null,
    val availableEnergyKwh: Double? = null,
    val maxChargePowerKw: Double? = null,
    val charging: Boolean? = null,
    val plugType: ObdPlugType? = null,
    val chargingPowerKw: Double? = null,
    val dcDcOutputV: Double? = null,
    val dcDcPowerW: Double? = null,
    val chargerTempC: Double? = null,
    val acSupplyVoltageV: Double? = null,
    val speedKmh: Double? = null,
    val odometerKm: Double? = null,
)

/** Vrai si au moins une mesure (hors état d'éveil seul) a été lue. */
fun ObdTelemetry.hasMeasurement(): Boolean =
    socUserPct != null ||
        socRealPct != null ||
        socDisplayPct != null ||
        packVoltageV != null ||
        packCurrentA != null ||
        packPowerKw != null ||
        cellMinV != null ||
        cellMaxV != null ||
        batteryAvgTempC != null ||
        batteryMinTempC != null ||
        batteryMaxTempC != null ||
        coolantTempC != null ||
        twelveVoltV != null ||
        availableEnergyKwh != null ||
        maxChargePowerKw != null ||
        charging != null ||
        plugType != null ||
        chargingPowerKw != null ||
        dcDcOutputV != null ||
        dcDcPowerW != null ||
        chargerTempC != null ||
        acSupplyVoltageV != null ||
        speedKmh != null ||
        odometerKm != null

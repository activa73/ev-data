package com.activa73.evdata.data.telemetry.obd

import com.activa73.evdata.domain.model.BatteryTelemetry
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.ObdPlugType
import com.activa73.evdata.domain.model.ObdTelemetry
import com.activa73.evdata.domain.model.ObdWakeState
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.VehicleTelemetryDetails
import kotlinx.datetime.Instant
import kotlin.math.roundToInt

/**
 * Transforme des lectures OBD décodées en [ObdTelemetry] puis en [TelemetrySnapshot].
 *
 * Règles :
 * - `DA 012C` est lu d'abord. S'il vaut `0` (superviseur endormi), les états
 *   de conduite du superviseur (`01F0`, repli odomètre `F4A6`) sont ignorés
 *   car ils peuvent garder une valeur par défaut (cf. frein `01F3`). Les états
 *   de charge (`3050`, `305A`, `F4B3`) restent utilisés : l'upstream les a
 *   validés en charge contact coupé, superviseur endormi. Si `012C` est absent
 *   ou inconnu, tous les états du superviseur sont neutralisés.
 * - `2D 4B04` n'est pas utilisé comme repli de vitesse pendant une charge
 *   (le calculateur de frein répond mal pendant les charges, upstream).
 * - Tous les champs absents restent `null`.
 */
object ObdTelemetryMapper {

    /** Loi expérimentale upstream (une seule voiture) : à valider sur la 26b. */
    const val DISPLAY_SOC_OFFSET_PCT = 3.45
    const val DISPLAY_SOC_SPAN = 0.94

    fun map(timestamp: Instant, values: Map<ObdDid, Double>): ObdTelemetry {
        val wakeState = wakeStateOf(value(values, ObdEcu.DA, 0x012C))
        val wakeKnown = wakeState != ObdWakeState.UNKNOWN
        val drivingStatesValid =
            wakeState == ObdWakeState.AWAKE || wakeState == ObdWakeState.READY

        val socUser = value(values, ObdEcu.DB, 0x9002)
            ?.takeIf { it > 0.0 && it <= 100.0 }
        val packVoltage = value(values, ObdEcu.DB, 0x9005)
        val packCurrent = value(values, ObdEcu.DB, 0x9284)
        val packPower = if (packVoltage != null && packCurrent != null) {
            packVoltage * packCurrent / 1000.0
        } else {
            null
        }

        val cellMin = value(values, ObdEcu.DB, 0x9009)
        val cellMax = value(values, ObdEcu.DB, 0x9007)
        val cellDelta = if (cellMin != null && cellMax != null) cellMax - cellMin else null

        // États de charge : valides aussi superviseur endormi (charge contact coupé).
        val charging = if (wakeKnown) {
            value(values, ObdEcu.DA, 0x3050)?.let(::chargingFlag)
        } else {
            null
        }
        val plugType = if (wakeKnown) {
            value(values, ObdEcu.DA, 0x305A)?.let(::plugTypeOf)
        } else {
            null
        }
        val measuredChargePower = if (wakeKnown) value(values, ObdEcu.DA, 0xF4B3) else null
        val computedChargePower = if (
            charging == true && packVoltage != null && packCurrent != null
        ) {
            // packCurrent est positif en décharge : en charge il est négatif.
            (-packCurrent * packVoltage / 1000.0).coerceAtLeast(0.0)
        } else {
            null
        }
        val chargingPower = measuredChargePower ?: computedChargePower

        val speed = if (drivingStatesValid) value(values, ObdEcu.DA, 0x01F0) else null
        // Odomètre : source superviseur DA F4A6, neutralisée si l'éveil n'est pas exploitable.
        val odometer = if (drivingStatesValid) value(values, ObdEcu.DA, 0xF4A6) else null

        return ObdTelemetry(
            updatedAt = timestamp,
            wakeState = wakeState,
            socUserPct = socUser,
            socRealPct = value(values, ObdEcu.DB, 0x9001),
            socDisplayPct = socUser?.let(::displaySocPct),
            packVoltageV = packVoltage,
            packCurrentA = packCurrent,
            packPowerKw = packPower,
            cellMinV = cellMin,
            cellMaxV = cellMax,
            cellDeltaV = cellDelta,
            batteryAvgTempC = value(values, ObdEcu.DB, 0x9012),
            batteryMinTempC = value(values, ObdEcu.DB, 0x9013),
            batteryMaxTempC = value(values, ObdEcu.DB, 0x9014),
            coolantTempC = value(values, ObdEcu.DB, 0x91CD),
            twelveVoltV = value(values, ObdEcu.DB, 0x9011),
            availableEnergyKwh = value(values, ObdEcu.DB, 0x91C8),
            maxChargePowerKw = value(values, ObdEcu.DB, 0x9018),
            charging = charging,
            plugType = plugType,
            chargingPowerKw = chargingPower,
            dcDcOutputV = value(values, ObdEcu.DD, 0x3004),
            dcDcPowerW = value(values, ObdEcu.DD, 0x3013),
            chargerTempC = value(values, ObdEcu.DD, 0x3022),
            acSupplyVoltageV = value(values, ObdEcu.DD, 0x5000),
            speedKmh = speed,
            odometerKm = odometer,
        )
    }

    fun toSnapshot(
        obd: ObdTelemetry,
        batteryCapacityKwh: Double? = null,
    ): TelemetrySnapshot {
        val estimatedRemainingMin = estimateChargingRemainingTimeMin(obd, batteryCapacityKwh)
        val battery = BatteryTelemetry(
            levelPct = obd.socDisplayPct,
            temperatureC = obd.batteryAvgTempC,
            availableEnergyKwh = obd.availableEnergyKwh,
            plugStatus = plugStatusOf(obd.plugType),
            plugType = obd.plugType,
            chargingPowerKw = obd.chargingPowerKw,
            chargingRemainingTimeMin = estimatedRemainingMin,
            chargingRemainingTimeEstimated = estimatedRemainingMin != null,
            updatedAt = obd.updatedAt,
        )
        val hasBatteryDetails = battery.levelPct != null ||
            battery.temperatureC != null ||
            battery.availableEnergyKwh != null ||
            battery.plugStatus != null ||
            battery.chargingPowerKw != null
        return TelemetrySnapshot(
            timestamp = obd.updatedAt,
            batteryPct = obd.socDisplayPct,
            odometerKm = obd.odometerKm,
            speedKmh = obd.speedKmh,
            chargingStatus = when (obd.charging) {
                true -> ChargingStatus.CHARGING
                false -> ChargingStatus.IDLE
                null -> ChargingStatus.UNKNOWN
            },
            chargingPowerKw = obd.chargingPowerKw,
            details = if (hasBatteryDetails) {
                VehicleTelemetryDetails(battery = battery)
            } else {
                null
            },
            source = TelemetrySource.OBD,
            obd = obd,
        )
    }

    /**
     * Estimation du temps restant jusqu'à 100 % à partir de l'énergie restante et de la
     * puissance de charge mesurée. Retourne null si les données sont insuffisantes.
     */
    private fun estimateChargingRemainingTimeMin(
        obd: ObdTelemetry,
        batteryCapacityKwh: Double?,
    ): Int? {
        if (obd.charging != true) return null
        val capacity = batteryCapacityKwh?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val soc = obd.socDisplayPct ?: return null
        val power = obd.chargingPowerKw?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val remainingKwh = capacity * (100 - soc.coerceIn(0, 100)) / 100.0
        if (remainingKwh <= 0.0) return null
        return (remainingKwh / power * 60.0).roundToInt().coerceAtLeast(1)
    }

    /** Conversion OBD de la prise vers l'échelle Kamereon (`0` débranché, `1` branché). */
    private fun plugStatusOf(plugType: ObdPlugType?): Int? = when (plugType) {
        ObdPlugType.NONE -> 0
        ObdPlugType.AC, ObdPlugType.DC -> 1
        ObdPlugType.UNKNOWN, null -> null
    }

    /** SoC tableau de bord estimé depuis la charge utilisateur (loi expérimentale upstream). */
    fun displaySocPct(userSocPct: Double): Int =
        ((userSocPct - DISPLAY_SOC_OFFSET_PCT) / DISPLAY_SOC_SPAN)
            .roundToInt()
            .coerceIn(0, 100)

    private fun value(values: Map<ObdDid, Double>, ecu: ObdEcu, did: Int): Double? =
        values[ObdDid(ecu, did)]

    private fun wakeStateOf(raw: Double?): ObdWakeState {
        if (raw == null || raw % 1.0 != 0.0) return ObdWakeState.UNKNOWN
        return when (raw.toInt()) {
            0 -> ObdWakeState.ASLEEP
            1 -> ObdWakeState.AWAKE
            3 -> ObdWakeState.READY
            else -> ObdWakeState.UNKNOWN
        }
    }

    private fun chargingFlag(raw: Double): Boolean? {
        if (raw % 1.0 != 0.0) return null
        return when (raw.toInt()) {
            0 -> false
            1 -> true
            else -> null
        }
    }

    private fun plugTypeOf(raw: Double): ObdPlugType {
        if (raw % 1.0 != 0.0) return ObdPlugType.UNKNOWN
        return when (raw.toInt()) {
            0 -> ObdPlugType.NONE
            1 -> ObdPlugType.AC
            2 -> ObdPlugType.DC
            else -> ObdPlugType.UNKNOWN
        }
    }
}

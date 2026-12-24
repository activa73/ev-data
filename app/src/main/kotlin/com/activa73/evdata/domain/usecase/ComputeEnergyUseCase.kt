package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.datetime.Instant
import javax.inject.Inject

data class MotionSample(
    val speedMs: Double,
    val altitudeM: Double,
    val timestamp: Instant,
)

data class EnergySample(
    val deltaEnergyJ: Double,
    val powerKw: Double,
    val recoveredEnergyJ: Double = 0.0,
)

/** Modèle physique du cahier des charges (§3.C), borné par le VehicleSpecs injecté. */
class ComputeEnergyUseCase @Inject constructor() {

    operator fun invoke(
        previous: MotionSample,
        current: MotionSample,
        specs: VehicleSpecs,
    ): EnergySample {
        val dtSec = (current.timestamp.toEpochMilliseconds() -
            previous.timestamp.toEpochMilliseconds()) / 1_000.0
        if (dtSec <= 0.0) return EnergySample(0.0, 0.0)

        val v1 = previous.speedMs.coerceAtLeast(0.0)
        val v2 = current.speedMs.coerceAtLeast(0.0)
        val vMoy = (v1 + v2) / 2.0

        val kinetic = 0.5 * specs.massKg * (v2 * v2 - v1 * v1)
        val potential = specs.massKg * GRAVITY * (current.altitudeM - previous.altitudeM)
        val forces = (
            specs.rollingResistance * specs.massKg * GRAVITY * vMoy +
                AIR_DENSITY * specs.frontalAreaDrag * vMoy * vMoy * vMoy / 2.0
            ) * dtSec
        val brute = kinetic + potential + forces

        val rawPowerKw = if (brute > 0.0) {
            brute / (specs.tractionEfficiency * dtSec * 1_000.0)
        } else {
            brute * specs.regenEfficiency / (dtSec * 1_000.0)
        }
        val powerKw = rawPowerKw.coerceIn(specs.maxRegenPowerKw, specs.maxTractionPowerKw)
        val recoveredEnergyJ = if (powerKw < 0.0) {
            -powerKw * dtSec * 1_000.0
        } else {
            0.0
        }

        return EnergySample(
            deltaEnergyJ = brute,
            powerKw = powerKw,
            recoveredEnergyJ = recoveredEnergyJ,
        )
    }

    private companion object {
        const val GRAVITY = 9.81
        const val AIR_DENSITY = 1.225
    }
}

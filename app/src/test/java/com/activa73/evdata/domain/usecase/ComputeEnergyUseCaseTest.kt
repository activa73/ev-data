package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ComputeEnergyUseCaseTest {

    private val useCase = ComputeEnergyUseCase()

    private val specs = VehicleSpecs(
        id = "test",
        name = "Test 52 kWh",
        preset = VehicleProfilePreset.CUSTOM,
        batteryCapacityKwh = 52.0,
        massKg = 1_500.0,
        frontalAreaDrag = 0.68,
        rollingResistance = 0.011,
        maxTractionPowerKw = 110.0,
        maxRegenPowerKw = -65.0,
        tractionEfficiency = 0.90,
        regenEfficiency = 0.70,
    )

    private fun sample(second: Long, speedMs: Double, altitudeM: Double = 0.0) =
        MotionSample(speedMs, altitudeM, Instant.fromEpochMilliseconds(second * 1_000L))

    @Test
    fun `flat constant speed gives traction power from rolling and drag`() {
        val result = useCase(sample(0, 10.0), sample(10, 10.0), specs)

        val forces = (0.011 * 1_500.0 * 9.81 * 10.0 +
            1.225 * 0.68 * 10.0 * 10.0 * 10.0 / 2.0) * 10.0
        val expected = forces / (0.90 * 10.0 * 1_000.0)

        assertEquals(expected, result.powerKw, 1e-9)
        assertEquals(forces, result.deltaEnergyJ, 1e-6)
    }

    @Test
    fun `deceleration produces negative regen power within bounds`() {
        val result = useCase(sample(0, 20.0), sample(10, 10.0), specs)

        assertEquals(true, result.powerKw < 0.0)
        assertEquals(true, result.powerKw >= specs.maxRegenPowerKw)
        assertEquals(true, result.powerKw <= specs.maxTractionPowerKw)
        assertEquals(-result.powerKw * 10.0 * 1_000.0, result.recoveredEnergyJ, 1e-6)
    }

    @Test
    fun `traction sample has no recovered energy`() {
        val result = useCase(sample(0, 10.0), sample(10, 10.0), specs)

        assertEquals(0.0, result.recoveredEnergyJ, 1e-9)
    }

    @Test
    fun `strong acceleration is capped at max traction power`() {
        val result = useCase(sample(0, 0.0), sample(1, 60.0), specs)

        assertEquals(specs.maxTractionPowerKw, result.powerKw, 1e-9)
    }

    @Test
    fun `strong downhill is capped at max regen power`() {
        val result = useCase(sample(0, 10.0), sample(1, 10.0, -1_000.0), specs)

        assertEquals(specs.maxRegenPowerKw, result.powerKw, 1e-9)
    }

    @Test
    fun `non positive time delta returns neutral sample`() {
        val result = useCase(sample(5, 10.0), sample(5, 20.0), specs)

        assertEquals(0.0, result.powerKw, 1e-9)
        assertEquals(0.0, result.deltaEnergyJ, 1e-9)
    }
}

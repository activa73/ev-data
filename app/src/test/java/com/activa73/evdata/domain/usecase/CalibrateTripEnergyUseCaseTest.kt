package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrateTripEnergyUseCaseTest {

    private val useCase = CalibrateTripEnergyUseCase()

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
    )

    @Test
    fun `short trip is not calibrated`() {
        val result = useCase(10.0, 4.9, 80, 70, specs)

        assertFalse(result.applied)
        assertEquals(1.0, result.correctionFactor, 1e-9)
        assertEquals(10.0, result.energyKwh, 1e-9)
    }

    @Test
    fun `small battery delta is not calibrated`() {
        val result = useCase(10.0, 20.0, 80, 78, specs)

        assertFalse(result.applied)
        assertEquals(10.0, result.energyKwh, 1e-9)
    }

    @Test
    fun `missing battery data is not calibrated`() {
        val result = useCase(10.0, 20.0, null, 70, specs)

        assertFalse(result.applied)
        assertEquals(10.0, result.energyKwh, 1e-9)
    }

    @Test
    fun `valid trip applies proportional correction`() {
        val result = useCase(10.0, 20.0, 80, 70, specs)

        assertTrue(result.applied)
        assertEquals(0.52, result.correctionFactor, 1e-9)
        assertEquals(5.2, result.energyKwh, 1e-9)
    }

    @Test
    fun `correction factor is clamped to upper bound`() {
        val result = useCase(1.0, 20.0, 90, 40, specs)

        assertTrue(result.applied)
        assertEquals(1.8, result.correctionFactor, 1e-9)
        assertEquals(1.8, result.energyKwh, 1e-9)
    }

    @Test
    fun `correction factor is clamped to lower bound`() {
        val result = useCase(100.0, 20.0, 80, 77, specs)

        assertTrue(result.applied)
        assertEquals(0.5, result.correctionFactor, 1e-9)
        assertEquals(50.0, result.energyKwh, 1e-9)
    }

    @Test
    fun `zero estimate is left untouched`() {
        val result = useCase(0.0, 20.0, 80, 70, specs)

        assertFalse(result.applied)
        assertEquals(0.0, result.energyKwh, 1e-9)
    }
}

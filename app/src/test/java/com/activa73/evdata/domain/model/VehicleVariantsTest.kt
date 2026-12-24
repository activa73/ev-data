package com.activa73.evdata.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleVariantsTest {

    @Test
    fun `mass includes driver and finish extra`() {
        assertEquals(1_425.0, VehicleVariants.massKg(VehicleBattery.KWH_40, VehicleFinish.EVOLUTION), 1e-9)
        assertEquals(1_455.0, VehicleVariants.massKg(VehicleBattery.KWH_40, VehicleFinish.TECHNO), 1e-9)
        assertEquals(1_580.0, VehicleVariants.massKg(VehicleBattery.KWH_52, VehicleFinish.ICONIC), 1e-9)
    }

    @Test
    fun `build sets battery power regen and finish`() {
        val specs = VehicleVariants.build(VehicleMotorization.P110, VehicleFinish.ICONIC)

        assertEquals(52.0, specs.batteryCapacityKwh, 1e-9)
        assertEquals(110.0, specs.maxTractionPowerKw, 1e-9)
        assertEquals(-65.0, specs.maxRegenPowerKw, 1e-9)
        assertEquals(1_580.0, specs.massKg, 1e-9)
        assertEquals(VehicleFinish.ICONIC, specs.finish)
        assertEquals(VehicleMotorization.P110, specs.motorization)
    }

    @Test
    fun `battery selection keeps only compatible motorization`() {
        assertEquals(
            VehicleMotorization.P90,
            VehicleVariants.compatibleMotorization(VehicleMotorization.P110, VehicleBattery.KWH_40),
        )
        assertEquals(
            VehicleMotorization.P70,
            VehicleVariants.compatibleMotorization(VehicleMotorization.P70, VehicleBattery.KWH_40),
        )
        assertEquals(
            VehicleMotorization.P110,
            VehicleVariants.compatibleMotorization(VehicleMotorization.P90, VehicleBattery.KWH_52),
        )
    }

    @Test
    fun `inference recovers variant from legacy specs`() {
        val legacy = VehicleSpecs(
            id = "r5-40",
            name = "R5 40 kWh",
            preset = VehicleProfilePreset.R5_40_KWH,
            batteryCapacityKwh = 40.0,
            massKg = 1_425.0,
            frontalAreaDrag = 0.68,
            rollingResistance = 0.011,
            maxTractionPowerKw = 90.0,
            maxRegenPowerKw = -55.0,
        )

        assertEquals(VehicleMotorization.P90, VehicleVariants.inferMotorization(legacy))
        assertEquals(VehicleBattery.KWH_40, VehicleVariants.inferBattery(legacy))
        assertEquals(VehicleFinish.EVOLUTION, VehicleVariants.inferFinish(legacy))
    }
}

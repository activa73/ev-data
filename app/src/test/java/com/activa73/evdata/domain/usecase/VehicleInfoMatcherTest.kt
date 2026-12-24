package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.VehicleBattery
import com.activa73.evdata.domain.model.VehicleFinish
import com.activa73.evdata.domain.repository.VehicleInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleInfoMatcherTest {

    @Test
    fun `full range estimate infers battery capacity`() {
        assertEquals(
            VehicleBattery.KWH_40,
            VehicleInfoMatcher.inferBattery(VehicleInfo(rangeKm = 200.0, batteryPct = 75)),
        )
        assertEquals(
            VehicleBattery.KWH_52,
            VehicleInfoMatcher.inferBattery(VehicleInfo(rangeKm = 320.0, batteryPct = 80)),
        )
    }

    @Test
    fun `vcd battery code takes precedence`() {
        val vcd = "PAVEH/X1316/HTB/EA3/A1/ELECX/LHDG/TEMP/2WDRV/52K0B/BTGAE"
        assertEquals(
            VehicleBattery.KWH_52,
            VehicleInfoMatcher.inferBattery(
                VehicleInfo(modelLabel = "RENAULT 5", rangeKm = 290.0, batteryPct = 82, vcd = vcd),
            ),
        )
        assertEquals(
            VehicleBattery.KWH_40,
            VehicleInfoMatcher.inferBattery(VehicleInfo(vcd = "PAVEH/X1316/40K0B/BTGAE")),
        )
    }

    @Test
    fun `real 52 kwh range estimate is not mistaken for 40 kwh`() {
        assertEquals(
            VehicleBattery.KWH_52,
            VehicleInfoMatcher.inferBattery(VehicleInfo(rangeKm = 290.0, batteryPct = 82)),
        )
    }

    @Test
    fun `model label capacity takes precedence`() {
        assertEquals(
            VehicleBattery.KWH_52,
            VehicleInfoMatcher.inferBattery(VehicleInfo(modelLabel = "R5 52 kWh", rangeKm = 100.0, batteryPct = 90)),
        )
        assertEquals(
            VehicleBattery.KWH_40,
            VehicleInfoMatcher.inferBattery(VehicleInfo(modelLabel = "R5 40 kWh")),
        )
    }

    @Test
    fun `missing data returns null battery`() {
        assertNull(VehicleInfoMatcher.inferBattery(VehicleInfo()))
    }

    @Test
    fun `finish is parsed from model label`() {
        assertEquals(VehicleFinish.TECHNO, VehicleInfoMatcher.inferFinish(VehicleInfo(modelLabel = "R5 E-Tech Techno")))
        assertEquals(VehicleFinish.ICONIC, VehicleInfoMatcher.inferFinish(VehicleInfo(modelLabel = "R5 Iconic")))
        assertEquals(VehicleFinish.ROLAND_GARROS, VehicleInfoMatcher.inferFinish(VehicleInfo(modelLabel = "R5 Roland-Garros")))
        assertNull(VehicleInfoMatcher.inferFinish(VehicleInfo(modelLabel = "R5 E-Tech")))
    }

    @Test
    fun `non electric energy is rejected`() {
        assertTrue(VehicleInfoMatcher.isElectric(VehicleInfo(energyCode = "ELEC")))
        assertTrue(VehicleInfoMatcher.isElectric(VehicleInfo()))
        assertFalse(VehicleInfoMatcher.isElectric(VehicleInfo(energyCode = "OTHER")))
    }
}

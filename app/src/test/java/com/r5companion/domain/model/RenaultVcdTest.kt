package com.r5companion.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RenaultVcdTest {

    @Test
    fun `decodes real 52 kwh vcd tokens`() {
        val raw = "PAVEH/X1316/HTB/EA3/A1/ELECX/LHDG/TEMP/2WDRV/1EVGB/" +
            "52K0B/BTGAE/VEC033/R5E1VE"

        val vcd = RenaultVcd.parse(raw)

        assertEquals(52.0, vcd?.batteryCapacityKwh)
        assertEquals("52K0B", vcd?.batteryToken)
        assertEquals("ELECX", vcd?.energyToken)
        assertEquals("1EVGB", vcd?.reducerToken)
        assertEquals("LHDG", vcd?.steeringToken)
        assertEquals("2WDRV", vcd?.drivetrainToken)
    }

    @Test
    fun `decodes 40 kwh vcd token`() {
        val vcd = RenaultVcd.parse("PAVEH/X1316/40K0B/BTGAE")

        assertEquals(40.0, vcd?.batteryCapacityKwh)
        assertEquals("40K0B", vcd?.batteryToken)
    }

    @Test
    fun `missing or partial token returns null`() {
        assertNull(RenaultVcd.parse(null)?.batteryCapacityKwh)
        assertNull(RenaultVcd.parse("")?.batteryCapacityKwh)
        assertNull(RenaultVcd.parse("PAVEH/X1316/152K0B/BTGAE")?.batteryCapacityKwh)
    }
}

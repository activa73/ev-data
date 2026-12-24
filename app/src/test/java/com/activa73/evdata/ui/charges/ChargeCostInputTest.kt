package com.activa73.evdata.ui.charges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChargeCostInputTest {

    @Test
    fun `parses french and english decimal separators`() {
        assertEquals(4.78, parseChargeCostInput("4,78") ?: 0.0, 1e-9)
        assertEquals(12.5, parseChargeCostInput(" 12.5 ") ?: 0.0, 1e-9)
        assertEquals(0.0, parseChargeCostInput("0") ?: -1.0, 1e-9)
    }

    @Test
    fun `rejects empty negative or invalid values`() {
        assertNull(parseChargeCostInput(""))
        assertNull(parseChargeCostInput("-2"))
        assertNull(parseChargeCostInput("abc"))
    }
}

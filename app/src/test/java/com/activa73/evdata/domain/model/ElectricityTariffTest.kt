package com.activa73.evdata.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ElectricityTariffTest {

    @Test
    fun `parses and formats hh mm`() {
        assertEquals(22 * 60, HcTimeRange.parseTime("22:00"))
        assertEquals(6 * 60 + 30, HcTimeRange.parseTime("6:30"))
        assertEquals(null, HcTimeRange.parseTime("24:00"))
        assertEquals(null, HcTimeRange.parseTime("12:60"))
        assertEquals("06:30", HcTimeRange.formatTime(6 * 60 + 30))
    }

    @Test
    fun `range crossing midnight contains evening and early morning`() {
        val night = HcTimeRange(22 * 60, 6 * 60)

        assertTrue(night.contains(22 * 60))
        assertTrue(night.contains(23 * 60 + 59))
        assertTrue(night.contains(0))
        assertTrue(night.contains(5 * 60 + 59))
        assertFalse(night.contains(6 * 60))
        assertFalse(night.contains(12 * 60))
    }

    @Test
    fun `same day range works normally`() {
        val midday = HcTimeRange(12 * 60, 14 * 60)

        assertFalse(midday.contains(11 * 60 + 59))
        assertTrue(midday.contains(12 * 60))
        assertTrue(midday.contains(13 * 60 + 30))
        assertFalse(midday.contains(14 * 60))
    }
}

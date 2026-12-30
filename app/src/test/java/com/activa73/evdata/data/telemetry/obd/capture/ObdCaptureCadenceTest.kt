package com.activa73.evdata.data.telemetry.obd.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ObdCaptureCadenceTest {

    @Test
    fun `la cadence par defaut est de 80 ms`() {
        assertEquals(80L, ObdCaptureState().intervalMs)
        assertEquals(80L, ObdCaptureManager.MIN_INTERVAL_MS)
    }

    @Test
    fun `la periode entre deux lectures depend du nombre de parametres`() {
        assertEquals(80L, sameParameterPeriodMs(80L, 1))
        assertEquals(160L, sameParameterPeriodMs(80L, 2))
        assertEquals(240L, sameParameterPeriodMs(80L, 3))
        assertEquals(400L, sameParameterPeriodMs(80L, 5))
        assertEquals(2000L, sameParameterPeriodMs(100L, 20))
    }

    @Test
    fun `aucune periode sans parametre ou avec une cadence invalide`() {
        assertNull(sameParameterPeriodMs(80L, 0))
        assertNull(sameParameterPeriodMs(80L, -1))
        assertNull(sameParameterPeriodMs(0L, 3))
        assertNull(sameParameterPeriodMs(-80L, 3))
    }
}

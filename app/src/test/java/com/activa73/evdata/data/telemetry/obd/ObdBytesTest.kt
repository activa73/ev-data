package com.activa73.evdata.data.telemetry.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ObdBytesTest {

    @Test
    fun `lecture big-endian non signee`() {
        assertEquals(0x12, ObdBytes.u8(listOf(0x12)))
        assertEquals(8000, ObdBytes.u16(listOf(0x1F, 0x40)))
        assertEquals(0x010203, ObdBytes.u24(listOf(0x01, 0x02, 0x03)))
        assertEquals(123456L, ObdBytes.u32(listOf(0x00, 0x01, 0xE2, 0x40)))
    }

    @Test
    fun `lecture signee en complement a deux`() {
        assertEquals(-1, ObdBytes.s16(listOf(0xFF, 0xFF)))
        assertEquals(-2, ObdBytes.s16(listOf(0xFF, 0xFE)))
        assertEquals(-100, ObdBytes.s32(listOf(0xFF, 0xFF, 0xFF, 0x9C)))
    }

    @Test
    fun `lecture avec offset`() {
        val bytes = listOf(0xAA, 0x00, 0x2A, 0xBB)
        assertEquals(42, ObdBytes.u16(bytes, offset = 1))
    }

    @Test
    fun `troncature levee`() {
        assertThrows(IllegalArgumentException::class.java) { ObdBytes.u16(listOf(0x01)) }
        assertThrows(IllegalArgumentException::class.java) {
            ObdBytes.u32(listOf(0x01, 0x02, 0x03))
        }
    }
}

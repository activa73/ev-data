package com.activa73.evdata.data.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMotionTest {

    @Test
    fun `moving gps speed requires car threshold`() {
        assertFalse(isPhoneGpsMoving(null))
        assertFalse(isPhoneGpsMoving(0.0))
        assertFalse(isPhoneGpsMoving(9.9))
        assertTrue(isPhoneGpsMoving(10.0))
        assertTrue(isPhoneGpsMoving(45.0))
    }
}

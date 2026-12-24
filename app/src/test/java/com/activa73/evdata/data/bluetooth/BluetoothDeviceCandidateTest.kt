package com.activa73.evdata.data.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothDeviceCandidateTest {

    @Test
    fun `recognizes renault and infotainment names`() {
        assertTrue(isLikelyVehicleName("RENAULT 5"))
        assertTrue(isLikelyVehicleName("EASYLINK-1234"))
        assertTrue(isLikelyVehicleName("OpenR Link"))
        assertTrue(isLikelyVehicleName("RN5-ABC"))
        assertTrue(isLikelyVehicleName("MY_CAR"))
    }

    @Test
    fun `rejects unrelated bluetooth devices`() {
        assertFalse(isLikelyVehicleName("JBL Flip 6"))
        assertFalse(isLikelyVehicleName("Pixel 10"))
        assertFalse(isLikelyVehicleName("Casque audio"))
    }
}

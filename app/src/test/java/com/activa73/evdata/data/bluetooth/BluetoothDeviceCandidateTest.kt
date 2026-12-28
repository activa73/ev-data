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

    @Test
    fun `recognizes obd adapters`() {
        assertTrue(isLikelyObdAdapterName("vLinker MC"))
        assertTrue(isLikelyObdAdapterName("Vgate vLinker MC"))
        assertTrue(isLikelyObdAdapterName("OBDII"))
        assertTrue(isLikelyObdAdapterName("ELM327"))
        assertTrue(isLikelyObdAdapterName("OBDLink MX+"))
    }

    @Test
    fun `rejects vehicle and unrelated names as obd adapter`() {
        assertFalse(isLikelyObdAdapterName("RENAULT 5"))
        assertFalse(isLikelyObdAdapterName("EASYLINK-1234"))
        assertFalse(isLikelyObdAdapterName("JBL Flip 6"))
        assertFalse(isLikelyObdAdapterName("Pixel 10"))
    }
}

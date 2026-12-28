package com.activa73.evdata.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripBluetoothLinkMonitorTest {

    private val vehicle = "AA:BB:CC:DD:EE:FF"
    private val dongle = "11:22:33:44:55:66"

    @Test
    fun `seuls les evenements du mac vehicule comptent`() {
        assertTrue(isVehicleBluetoothEvent(vehicle, dongle, vehicle.lowercase()))
        assertTrue(isVehicleBluetoothEvent(vehicle, null, vehicle))
    }

    @Test
    fun `les evenements du dongle obd sont ignores sans bloquer`() {
        assertFalse(isVehicleBluetoothEvent(vehicle, dongle, dongle))
        assertFalse(isVehicleBluetoothEvent(vehicle, dongle, dongle.lowercase()))
        assertFalse(isVehicleBluetoothEvent(vehicle, dongle, "99:88:77:66:55:44"))
        assertFalse(isVehicleBluetoothEvent(null, dongle, vehicle))
        assertFalse(isVehicleBluetoothEvent(vehicle, dongle, null))
    }
}

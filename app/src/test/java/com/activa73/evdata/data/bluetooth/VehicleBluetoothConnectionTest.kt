package com.activa73.evdata.data.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleBluetoothConnectionTest {

    private val vehicle = "AA:BB:CC:DD:EE:FF"

    @Test
    fun `refuse si aucun mac vehicule n'est configure`() {
        assertFalse(isVehicleMacConnected(null, listOf(vehicle)))
        assertFalse(isVehicleMacConnected("", listOf(vehicle)))
        assertFalse(isVehicleMacConnected("   ", listOf(vehicle)))
    }

    @Test
    fun `accepte uniquement le mac vehicule connecte sans tenir compte de la casse`() {
        assertTrue(isVehicleMacConnected(vehicle, listOf("11:22:33:44:55:66", vehicle.lowercase())))
        assertTrue(isVehicleMacConnected(" $vehicle ", listOf(vehicle)))
    }

    @Test
    fun `refuse un autre appareil connecte ou une liste vide`() {
        assertFalse(isVehicleMacConnected(vehicle, emptyList()))
        assertFalse(isVehicleMacConnected(vehicle, listOf("11:22:33:44:55:66", null)))
    }
}

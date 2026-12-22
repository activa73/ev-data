package com.r5companion.ui.charges

import com.r5companion.data.datastore.VehicleProfilePresets
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeSimulationsTest {

    @Test
    fun `builds three simulations using active vehicle specs`() {
        val specs = VehicleProfilePresets.R5_40
        val simulations = buildSimulatedCharges(
            specs = specs,
            now = Instant.parse("2026-12-23T12:00:00Z"),
        )

        assertEquals(3, simulations.size)
        simulations.forEach { charge ->
            assertEquals(specs.id, charge.vehicleProfileId)
            assertEquals(specs.name, charge.vehicleProfileName)
            assertEquals(specs.batteryCapacityKwh, charge.batteryCapacityKwh, 1e-9)
            assertFalse(charge.isSynced)
            assertTrue((charge.energyAddedKwh ?: 0.0) > 0.0)
        }
        assertEquals(
            0.54 * specs.batteryCapacityKwh,
            simulations.first().energyAddedKwh ?: 0.0,
            1e-9,
        )
        assertNull(simulations.firstOrNull { it.endTime == null })
        assertEquals("DOMICILE", simulations[0].locationName)
        assertEquals("TRAVAIL", simulations[1].locationName)
        assertNull(simulations[2].locationName)
    }
}

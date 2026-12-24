package com.activa73.evdata.domain.model

import kotlinx.datetime.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeTest {

    private fun charge(
        locationType: ChargeLocation = ChargeLocation.EXTERIEUR,
        locationName: String? = null,
    ) = Charge(
        id = "charge",
        vehicleProfileId = "profile",
        vehicleProfileName = "R5",
        batteryCapacityKwh = 52.0,
        startTime = Instant.parse("2026-12-23T22:00:00Z"),
        locationType = locationType,
        locationName = locationName,
    )

    @Test
    fun `home is detected from location type or category name`() {
        assertTrue(charge(locationType = ChargeLocation.DOMICILE).isHomeCharge())
        assertTrue(charge(locationName = "DOMICILE").isHomeCharge())
        assertTrue(charge(locationName = "domicile").isHomeCharge())
        assertFalse(charge(locationType = ChargeLocation.TRAVAIL, locationName = "TRAVAIL").isHomeCharge())
        assertFalse(charge(locationName = "Bureau").isHomeCharge())
    }
}

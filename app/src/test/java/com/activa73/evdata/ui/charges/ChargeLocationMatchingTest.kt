package com.activa73.evdata.ui.charges

import com.activa73.evdata.domain.model.Charge
import kotlinx.datetime.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeLocationMatchingTest {

    private fun charge(id: String, latitude: Double?, longitude: Double?) = Charge(
        id = id,
        vehicleProfileId = "test",
        vehicleProfileName = "Test",
        batteryCapacityKwh = 52.0,
        startTime = Instant.parse("2026-12-21T09:00:00Z"),
        latitude = latitude,
        longitude = longitude,
    )

    @Test
    fun `matches same charge and nearby charges within gps margin`() {
        val reference = charge("ref", 45.9919, 5.9514)
        val nearby = charge("near", 45.9928, 5.9514)
        val far = charge("far", 45.9969, 5.9514)
        val withoutGps = charge("none", null, null)

        assertTrue(isWithinChargeMargin(reference, reference))
        assertTrue(isWithinChargeMargin(nearby, reference))
        assertFalse(isWithinChargeMargin(far, reference))
        assertFalse(isWithinChargeMargin(withoutGps, reference))
    }
}

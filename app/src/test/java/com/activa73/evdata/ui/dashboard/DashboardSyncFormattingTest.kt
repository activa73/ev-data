package com.activa73.evdata.ui.dashboard

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardSyncFormattingTest {

    private val start = Instant.parse("2026-12-23T08:00:00Z")
    private val end = Instant.parse("2026-12-23T08:30:00Z")

    private fun trip(
        id: String,
        isSynced: Boolean,
        endTime: Instant? = end,
    ) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = start,
            endTime = endTime,
            isSynced = isSynced,
        ),
    )

    private fun charge(
        id: String,
        isSynced: Boolean,
        endTime: Instant? = end,
    ) = Charge(
        id = id,
        vehicleProfileId = "test",
        vehicleProfileName = "Test",
        batteryCapacityKwh = 52.0,
        startTime = start,
        endTime = endTime,
        isSynced = isSynced,
    )

    @Test
    fun `counts completed unsynced trips and charges only`() {
        val trips = listOf(
            trip("pending", isSynced = false),
            trip("synced", isSynced = true),
            trip("active", isSynced = false, endTime = null),
        )
        val charges = listOf(
            charge("pending", isSynced = false),
            charge("synced", isSynced = true),
            charge("active", isSynced = false, endTime = null),
        )

        assertEquals(2, countPendingSync(trips, charges))
        assertEquals(0, countPendingSync(trips, charges, TelemetrySource.MOCK))
        assertEquals(2, countPendingSync(trips, charges, TelemetrySource.KAMEREON))
    }

    @Test
    fun `formats synced and pending badge labels`() {
        assertEquals("Synchronisé", syncBadgeLabel(0))
        assertEquals("Synchronisé", syncBadgeLabel(-1))
        assertEquals("En attente · 3", syncBadgeLabel(3))
        assertEquals("Synchronisation…", syncBadgeLabel(3, isSyncing = true))
    }
}

package com.r5companion.ui.dashboard

import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.VehicleTelemetryDetails
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardTelemetryFormattingTest {

    @Test
    fun `formats telemetry source labels`() {
        assertEquals("Kamereon", telemetrySourceLabel(TelemetrySource.KAMEREON))
        assertEquals("Mock (simulation)", telemetrySourceLabel(TelemetrySource.MOCK))
        assertEquals("MQTT", telemetrySourceLabel(TelemetrySource.MQTT))
        assertEquals("—", telemetrySourceLabel(null))
    }

    @Test
    fun `kamereon uses latest real vehicle timestamp`() {
        val batteryUpdate = Instant.parse("2026-12-23T09:30:00Z")
        val locationUpdate = Instant.parse("2026-12-23T10:15:00Z")
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T10:20:00Z"),
            source = TelemetrySource.KAMEREON,
            details = VehicleTelemetryDetails(
                battery = com.r5companion.domain.model.BatteryTelemetry(updatedAt = batteryUpdate),
                location = com.r5companion.domain.model.LocationTelemetry(
                    latitude = 48.8566,
                    longitude = 2.3522,
                    updatedAt = locationUpdate,
                ),
            ),
        )

        assertEquals(locationUpdate, vehicleLastUpdateAt(snapshot))
    }

    @Test
    fun `kamereon without real timestamp stays unknown`() {
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T10:20:00Z"),
            source = TelemetrySource.KAMEREON,
        )

        assertNull(vehicleLastUpdateAt(snapshot))
    }

    @Test
    fun `last refresh uses snapshot timestamp even when vehicle data is older`() {
        val snapshotTime = Instant.parse("2026-12-23T10:20:00Z")
        val vehicleUpdate = Instant.parse("2026-12-22T19:57:00Z")
        val snapshot = TelemetrySnapshot(
            timestamp = snapshotTime,
            source = TelemetrySource.KAMEREON,
            details = VehicleTelemetryDetails(
                battery = com.r5companion.domain.model.BatteryTelemetry(updatedAt = vehicleUpdate),
            ),
        )

        assertEquals(snapshotTime, lastRefreshAt(snapshot))
        assertEquals(vehicleUpdate, vehicleLastUpdateAt(snapshot))
    }

    @Test
    fun `mock falls back to snapshot timestamp`() {
        val snapshotTime = Instant.parse("2026-12-23T10:20:00Z")
        val snapshot = TelemetrySnapshot(
            timestamp = snapshotTime,
            source = TelemetrySource.MOCK,
        )

        assertEquals(snapshotTime, vehicleLastUpdateAt(snapshot))
    }
}

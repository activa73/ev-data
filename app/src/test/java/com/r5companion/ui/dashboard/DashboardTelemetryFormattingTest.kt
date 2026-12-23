package com.r5companion.ui.dashboard

import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.VehicleTelemetryDetails
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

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

    @Test
    fun `freshness line is compact on a single line`() {
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            source = TelemetrySource.KAMEREON,
            details = VehicleTelemetryDetails(
                battery = com.r5companion.domain.model.BatteryTelemetry(
                    updatedAt = Instant.parse("2026-12-22T19:57:00Z"),
                ),
            ),
        )

        assertEquals(
            "Kamereon · 22/12/26 19:57 · 23/12/26 09:47",
            dashboardFreshnessLine(snapshot, ZoneId.of("UTC")),
        )
    }

    @Test
    fun `freshness line handles missing data`() {
        assertEquals("— · — · —", dashboardFreshnessLine(null, ZoneId.of("UTC")))
    }

    @Test
    fun `charging details line shows remaining time and power only when charging`() {
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            chargingStatus = com.r5companion.domain.model.ChargingStatus.CHARGING,
            chargingPowerKw = 7.4,
            details = VehicleTelemetryDetails(
                battery = com.r5companion.domain.model.BatteryTelemetry(
                    chargingRemainingTimeMin = 135,
                ),
            ),
        )
        val idle = snapshot.copy(
            chargingStatus = com.r5companion.domain.model.ChargingStatus.IDLE,
        )

        assertEquals("Temps restant : 2 h 15 min · Puissance : 7,4 kW", chargingDetailsLine(snapshot))
        assertNull(chargingDetailsLine(idle))
        assertNull(chargingDetailsLine(null))
    }

    @Test
    fun `charging details line tolerates missing values`() {
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            chargingStatus = com.r5companion.domain.model.ChargingStatus.CHARGING,
        )

        assertEquals("Temps restant : — · Puissance : —", chargingDetailsLine(snapshot))
    }

    @Test
    fun `formats remaining charge time and power in french`() {
        assertEquals("45 min", formatRemainingTime(45))
        assertEquals("1 h", formatRemainingTime(60))
        assertEquals("2 h 15 min", formatRemainingTime(135))
        assertEquals("0 min", formatRemainingTime(0))
        assertNull(formatRemainingTime(null))

        assertEquals("7 kW", formatChargingPower(7.0))
        assertEquals("7,4 kW", formatChargingPower(7.4))
        assertNull(formatChargingPower(null))
    }
}

package com.activa73.evdata.ui.dashboard

import com.activa73.evdata.domain.model.BatteryTelemetry
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.ClimateTelemetry
import com.activa73.evdata.domain.model.HvacStatus
import com.activa73.evdata.domain.model.ObdPlugType
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.VehicleTelemetryDetails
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
        assertEquals("OBD2", telemetrySourceLabel(TelemetrySource.OBD))
        assertEquals("—", telemetrySourceLabel(null))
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
                battery = com.activa73.evdata.domain.model.BatteryTelemetry(updatedAt = batteryUpdate),
                location = com.activa73.evdata.domain.model.LocationTelemetry(
                    latitude = 0.0,
                    longitude = 0.0,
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
                battery = com.activa73.evdata.domain.model.BatteryTelemetry(updatedAt = vehicleUpdate),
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
                battery = com.activa73.evdata.domain.model.BatteryTelemetry(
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
            chargingStatus = com.activa73.evdata.domain.model.ChargingStatus.CHARGING,
            chargingPowerKw = 7.4,
            details = VehicleTelemetryDetails(
                battery = com.activa73.evdata.domain.model.BatteryTelemetry(
                    chargingRemainingTimeMin = 135,
                ),
            ),
        )
        val idle = snapshot.copy(
            chargingStatus = com.activa73.evdata.domain.model.ChargingStatus.IDLE,
        )
        val complete = snapshot.copy(
            chargingStatus = com.activa73.evdata.domain.model.ChargingStatus.COMPLETE,
        )

        assertEquals(
            "Temps restant : 2 h 15 min · Fin : 12:02 · Puissance : 7,4 kW",
            chargingDetailsLine(snapshot, ZoneId.of("UTC")),
        )
        val estimated = snapshot.copy(
            details = snapshot.details?.copy(
                battery = snapshot.details?.battery?.copy(
                    chargingRemainingTimeEstimated = true,
                ),
            ),
        )
        assertEquals(
            "Temps restant : ~2 h 15 min · Fin : 12:02 · Puissance : 7,4 kW",
            chargingDetailsLine(estimated, ZoneId.of("UTC")),
        )
        assertNull(chargingDetailsLine(idle))
        assertNull(chargingDetailsLine(complete))
        assertNull(chargingDetailsLine(null))
    }

    @Test
    fun `charging details line tolerates missing values`() {
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            chargingStatus = com.activa73.evdata.domain.model.ChargingStatus.CHARGING,
        )

        assertEquals(
            "Temps restant : — · Fin : — · Puissance : —",
            chargingDetailsLine(snapshot, ZoneId.of("UTC")),
        )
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

    @Test
    fun `plug and battery line shows available kamereon values`() {
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            details = VehicleTelemetryDetails(
                battery = BatteryTelemetry(plugStatus = 1, temperatureC = 18.5),
            ),
        )

        assertEquals(
            "Branchement : Branché · Batterie : 18,5 °C",
            dashboardPlugAndBatteryLine(snapshot),
        )
        assertEquals(
            "Branchement : Débranché · Batterie : 18 °C",
            dashboardPlugAndBatteryLine(
                snapshot.copy(
                    details = VehicleTelemetryDetails(
                        battery = BatteryTelemetry(plugStatus = 0, temperatureC = 18.0),
                    ),
                ),
            ),
        )
        assertEquals(
            "Branchement : Code 7",
            dashboardPlugAndBatteryLine(
                snapshot.copy(
                    details = VehicleTelemetryDetails(
                        battery = BatteryTelemetry(plugStatus = 7),
                    ),
                ),
            ),
        )
        assertEquals(
            "Branchement : Branché (DC) · Batterie : 18,5 °C",
            dashboardPlugAndBatteryLine(
                snapshot.copy(
                    details = VehicleTelemetryDetails(
                        battery = BatteryTelemetry(
                            plugStatus = 1,
                            plugType = ObdPlugType.DC,
                            temperatureC = 18.5,
                        ),
                    ),
                ),
            ),
        )
        assertNull(dashboardPlugAndBatteryLine(null))
        assertNull(
            dashboardPlugAndBatteryLine(
                snapshot.copy(details = VehicleTelemetryDetails(battery = BatteryTelemetry())),
            ),
        )
    }

    @Test
    fun `climate line shows internal temperature and hvac status`() {
        val snapshot = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            hvacStatus = HvacStatus.OFF,
            details = VehicleTelemetryDetails(
                climate = ClimateTelemetry(
                    status = HvacStatus.UNKNOWN,
                    internalTemperatureC = 14.0,
                ),
            ),
        )

        assertEquals(
            "Habitacle : 14 °C · Climatisation : Éteinte",
            dashboardClimateLine(snapshot),
        )
        assertEquals(
            "Climatisation : Allumée",
            dashboardClimateLine(
                snapshot.copy(
                    hvacStatus = HvacStatus.ON,
                    details = VehicleTelemetryDetails(
                        climate = ClimateTelemetry(
                            status = HvacStatus.UNKNOWN,
                            internalTemperatureC = null,
                        ),
                    ),
                ),
            ),
        )
        assertEquals(
            "Habitacle : 12,5 °C",
            dashboardClimateLine(
                snapshot.copy(
                    hvacStatus = HvacStatus.UNKNOWN,
                    details = VehicleTelemetryDetails(
                        climate = ClimateTelemetry(
                            status = HvacStatus.UNKNOWN,
                            internalTemperatureC = 12.5,
                        ),
                    ),
                ),
            ),
        )
        assertNull(dashboardClimateLine(null))
        assertNull(
            dashboardClimateLine(
                snapshot.copy(
                    hvacStatus = HvacStatus.UNKNOWN,
                    details = VehicleTelemetryDetails(),
                ),
            ),
        )
    }

    @Test
    fun `vehicle status shows en route when a trip is active`() {
        val idle = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            chargingStatus = ChargingStatus.IDLE,
        )
        val charging = idle.copy(chargingStatus = ChargingStatus.CHARGING)

        assertEquals("Stationnée", vehicleStatusLabel(idle, tripActive = false))
        assertEquals("En route", vehicleStatusLabel(idle, tripActive = true))
        assertEquals("En charge", vehicleStatusLabel(charging, tripActive = true))
        assertEquals("En route", vehicleStatusLabel(null, tripActive = true))
        assertEquals("—", vehicleStatusLabel(null, tripActive = false))
    }

    @Test
    fun `vehicle status shows en route from obd speed without active trip`() {
        val moving = TelemetrySnapshot(
            timestamp = Instant.parse("2026-12-23T09:47:00Z"),
            source = TelemetrySource.OBD,
            chargingStatus = ChargingStatus.IDLE,
            speedKmh = 42.0,
        )
        val parked = moving.copy(speedKmh = 0.0)
        val charging = moving.copy(chargingStatus = ChargingStatus.CHARGING)

        assertEquals("En route", vehicleStatusLabel(moving, tripActive = false))
        assertEquals("Stationnée", vehicleStatusLabel(parked, tripActive = false))
        assertEquals("En charge", vehicleStatusLabel(charging, tripActive = false))
    }
}

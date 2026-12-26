package com.activa73.evdata.ui.widget

import com.activa73.evdata.data.widget.WidgetTelemetry
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySource
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class WidgetFormattingTest {

    @Test
    fun `formats battery and range values`() {
        val data = WidgetTelemetry(batteryPct = 82, rangeKm = 312.4)

        assertEquals("82 %", widgetBatteryText(data))
        assertEquals("312 km", widgetRangeText(data))
        assertEquals("—", widgetBatteryText(WidgetTelemetry()))
        assertEquals("—", widgetRangeText(WidgetTelemetry()))
    }

    @Test
    fun `chooses most useful status`() {
        val charging = WidgetTelemetry(
            chargingStatus = ChargingStatus.CHARGING,
            chargingPowerKw = 7.4,
        )
        assertEquals("En charge · 7,4 kW", widgetStatusText(charging, tripActive = true))
        assertEquals(
            "En charge",
            widgetStatusText(
                charging.copy(chargingPowerKw = null),
                tripActive = false,
            ),
        )
        assertEquals(
            "En route",
            widgetStatusText(
                WidgetTelemetry(chargingStatus = ChargingStatus.IDLE),
                tripActive = true,
            ),
        )
        assertEquals(
            "Charge terminée",
            widgetStatusText(
                WidgetTelemetry(chargingStatus = ChargingStatus.COMPLETE),
                tripActive = false,
            ),
        )
        assertEquals(
            "Branché",
            widgetStatusText(
                WidgetTelemetry(chargingStatus = ChargingStatus.IDLE, plugStatus = 1),
                tripActive = false,
            ),
        )
        assertEquals(
            "Stationnée",
            widgetStatusText(
                WidgetTelemetry(chargingStatus = ChargingStatus.IDLE, plugStatus = 0),
                tripActive = false,
            ),
        )
        assertEquals("—", widgetStatusText(WidgetTelemetry(), tripActive = false))
    }

    @Test
    fun `formats freshness line`() {
        val data = WidgetTelemetry(
            updatedAt = Instant.parse("2026-12-23T09:47:00Z"),
            source = TelemetrySource.KAMEREON,
        )

        assertEquals(
            "Kamereon · 23/12/26 09:47",
            widgetFreshnessText(data, ZoneId.of("UTC")),
        )
        assertNull(widgetFreshnessText(WidgetTelemetry()))
    }
}

package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class ComputeChargeCostUseCaseTest {

    private val useCase = ComputeChargeCostUseCase()
    private val settings = UserSettings(
        activeProfile = VehicleSpecs(
            id = "test",
            name = "Test",
            preset = VehicleProfilePreset.CUSTOM,
            batteryCapacityKwh = 52.0,
            massKg = 1500.0,
            frontalAreaDrag = 0.68,
            rollingResistance = 0.011,
            maxTractionPowerKw = 110.0,
            maxRegenPowerKw = -65.0,
        ),
        tariffType = ElectricityTariffType.HP_HC,
        tariffHcEurPerKwh = 0.20,
        tariffHpEurPerKwh = 0.27,
        hcRanges = listOf(HcTimeRange.DEFAULT_NIGHT),
    )

    private fun minute(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun `night charging uses off peak tariff`() {
        assertEquals(2.0, useCase(10.0, minute(2), settings), 1e-9)
        assertEquals(2.0, useCase(10.0, minute(23), settings), 1e-9)
    }

    @Test
    fun `daytime charging uses peak tariff`() {
        assertEquals(2.7, useCase(10.0, minute(12), settings), 1e-9)
        assertEquals(2.7, useCase(10.0, minute(6), settings), 1e-9)
    }

    @Test
    fun `22h is off peak`() {
        assertEquals(2.0, useCase(10.0, minute(22), settings), 1e-9)
    }

    @Test
    fun `standard tariff is used all day`() {
        val standard = settings.copy(
            tariffType = ElectricityTariffType.STANDARD,
            tariffStandardEurPerKwh = 0.30,
        )

        assertEquals(3.0, useCase(10.0, minute(2), standard), 1e-9)
        assertEquals(3.0, useCase(10.0, minute(12), standard), 1e-9)
    }

    @Test
    fun `two off peak ranges in the same day are supported`() {
        val twoRanges = settings.copy(
            hcRanges = listOf(
                HcTimeRange(2 * 60, 6 * 60),
                HcTimeRange(12 * 60, 14 * 60),
            ),
        )

        assertEquals(2.0, useCase(10.0, minute(3), twoRanges), 1e-9)
        assertEquals(2.0, useCase(10.0, minute(13), twoRanges), 1e-9)
        assertEquals(2.7, useCase(10.0, minute(10), twoRanges), 1e-9)
    }

    @Test
    fun `duration cost splits energy between peak and off peak`() {
        val start = Instant.parse("2026-12-23T21:00:00Z")
        val end = Instant.parse("2026-12-23T23:00:00Z")

        val cost = useCase(10.0, start, end, settings, ZoneId.of("UTC"))

        assertEquals(2.35, cost, 1e-9)
    }

    @Test
    fun `duration cost uses standard tariff all day`() {
        val standard = settings.copy(
            tariffType = ElectricityTariffType.STANDARD,
            tariffStandardEurPerKwh = 0.30,
        )
        val cost = useCase(
            10.0,
            Instant.parse("2026-12-23T21:00:00Z"),
            Instant.parse("2026-12-23T23:00:00Z"),
            standard,
            ZoneId.of("UTC"),
        )

        assertEquals(3.0, cost, 1e-9)
    }
}

package com.r5companion.domain.usecase

import com.r5companion.domain.model.VehicleProfilePreset
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Test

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
        tariffHcEurPerKwh = 0.20,
        tariffHpEurPerKwh = 0.27,
    )

    @Test
    fun `night charging uses off peak tariff`() {
        assertEquals(2.0, useCase(10.0, 2, settings), 1e-9)
    }

    @Test
    fun `daytime charging uses peak tariff`() {
        assertEquals(2.7, useCase(10.0, 12, settings), 1e-9)
    }

    @Test
    fun `22h is off peak`() {
        assertEquals(2.0, useCase(10.0, 22, settings), 1e-9)
    }
}

package com.activa73.evdata.data.remote.supabase.dto

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseDtoSerializationTest {

    @Test
    fun `TripDto envoie toujours category PERSO et les champs null`() {
        val dto = TripDto(
            id = "trip-1",
            userId = "user-1",
            vehicleProfileName = "R5 52",
            batteryCapacityKwh = 52.0,
            startTime = "2026-12-24T10:00:00Z",
            endTime = null,
            startAddress = null,
            endAddress = null,
            distanceKm = 1.0,
            durationSec = 60,
            avgSpeedKmh = 10.0,
            maxSpeedKmh = 20.0,
            elevationGainM = 0.0,
            elevationLossM = 0.0,
            startBatteryPct = 80,
            endBatteryPct = 80,
            energyConsumedKwh = 1.0,
            regeneratedKwh = 0.0,
            consumptionKwh100Km = 16.0,
            estimatedCostEur = 0.15,
            ecoScore = null,
            category = "PERSO",
            createdAt = "2026-12-24T10:00:00Z",
            driverLabel = null,
            updatedAt = "2026-12-24T10:05:00Z",
            deletedAt = null,
            duplicateOf = null,
        )
        val json = Json.encodeToString(dto)
        assertTrue(json.contains("\"category\":\"PERSO\""))
        assertTrue(json.contains("\"driver_label\":null"))
        assertTrue(json.contains("\"deleted_at\":null"))
        assertTrue(json.contains("\"duplicate_of\":null"))
        assertTrue(json.contains("\"eco_score\":null"))
        assertTrue(json.contains("\"updated_at\":\"2026-12-24T10:05:00Z\""))
    }

    @Test
    fun `ChargeDto envoie driver_label null et location_type`() {
        val dto = ChargeDto(
            id = "charge-1",
            userId = "user-1",
            vehicleProfileName = "R5 52",
            batteryCapacityKwh = 52.0,
            startTime = "2026-12-24T10:00:00Z",
            endTime = null,
            locationType = "DOMICILE",
            locationName = "DOMICILE",
            latitude = null,
            longitude = null,
            startBatteryPct = 50,
            endBatteryPct = 80,
            energyAddedKwh = 15.6,
            avgPowerKw = 7.4,
            costEur = 2.5,
            createdAt = "2026-12-24T10:00:00Z",
            driverLabel = null,
            updatedAt = "2026-12-24T10:05:00Z",
            deletedAt = null,
            duplicateOf = null,
        )
        val json = Json.encodeToString(dto)
        assertTrue(json.contains("\"driver_label\":null"))
        assertTrue(json.contains("\"location_type\":\"DOMICILE\""))
        assertTrue(json.contains("\"deleted_at\":null"))
    }
}

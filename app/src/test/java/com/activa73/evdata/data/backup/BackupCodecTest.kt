package com.activa73.evdata.data.backup

import com.activa73.evdata.data.local.entity.ChargeEntity
import com.activa73.evdata.data.local.entity.ChargeSampleEntity
import com.activa73.evdata.data.local.entity.ChargingPlaceEntity
import com.activa73.evdata.data.local.entity.TripEntity
import com.activa73.evdata.data.local.entity.TripPointEntity
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val start = Instant.parse("2026-12-23T15:20:00Z")
    private val end = Instant.parse("2026-12-23T15:26:00Z")

    private val profile = VehicleSpecs(
        id = "r5-52",
        name = "R5 52 kWh",
        preset = VehicleProfilePreset.R5_52_KWH,
        batteryCapacityKwh = 52.0,
        massKg = 1580.0,
        frontalAreaDrag = 0.68,
        rollingResistance = 0.011,
        maxTractionPowerKw = 110.0,
        maxRegenPowerKw = -65.0,
    )

    private val settings = UserSettings(
        activeProfile = profile,
        telemetrySource = TelemetrySource.KAMEREON,
        bluetoothMacAddress = "AA:BB:CC:DD:EE:FF",
        tariffType = ElectricityTariffType.HP_HC,
        tariffStandardEurPerKwh = 0.27,
        tariffHcEurPerKwh = 0.20,
        tariffHpEurPerKwh = 0.31,
        hcRanges = listOf(HcTimeRange(22 * 60, 6 * 60), HcTimeRange(12 * 60, 14 * 60)),
        thermalConsumptionL100 = 6.5,
        thermalFuelEurPerL = 1.85,
        idleTimeoutMin = 12,
        interfaceColor = InterfaceColor.VERT_POP,
        driverName = "Julie",
        obdEnabled = true,
        obdDeviceMacAddress = "11:22:33:44:55:66",
    )

    private val tripEntity = TripEntity(
        id = "trip-1",
        vehicleProfileId = "r5-52",
        vehicleProfileName = "R5 52 kWh",
        batteryCapacityKwh = 52.0,
        startTime = start,
        endTime = end,
        distanceKm = 5.0,
        durationSec = 360,
        avgSpeedKmh = 50.0,
        maxSpeedKmh = 70.0,
        elevationGainM = 12.0,
        elevationLossM = 8.0,
        startBatteryPct = 82,
        endBatteryPct = 80,
        energyConsumedKwh = 1.2,
        regeneratedKwh = 0.1,
        consumptionKwh100Km = 22.0,
        estimatedCostEur = 0.34,
        ecoScore = 87,
        category = "PRO",
        isSynced = true,
        createdAt = start,
        driverLabel = "Cyprien",
        updatedAt = end,
        deletedAt = null,
        duplicateOf = null,
    )

    private val pointEntity = TripPointEntity(
        tripId = "trip-1",
        sequence = 0,
        latitude = 45.9,
        longitude = 5.9,
        speedKmh = 25.0,
        altitudeMeters = 410.0,
        powerKw = 12.5,
        timestamp = start,
    )

    private val chargeEntity = ChargeEntity(
        id = "charge-1",
        vehicleProfileId = "r5-52",
        vehicleProfileName = "R5 52 kWh",
        batteryCapacityKwh = 52.0,
        startTime = start,
        endTime = end,
        locationType = ChargeLocation.DOMICILE,
        locationName = "DOMICILE",
        latitude = 45.91,
        longitude = 5.91,
        startBatteryPct = 84,
        endBatteryPct = 100,
        energyAddedKwh = 8.3,
        avgPowerKw = 3.0,
        costEur = 1.75,
        isSynced = true,
        createdAt = start,
        driverLabel = "Julie",
        updatedAt = end,
    )

    private val sampleEntity = ChargeSampleEntity(
        chargeId = "charge-1",
        timestamp = Instant.fromEpochMilliseconds(start.toEpochMilliseconds() + 60_000L),
        batteryPct = 90,
        powerKw = 7.4,
        isSynced = true,
    )

    private val placeEntity = ChargingPlaceEntity(
        id = "place-1",
        name = "DOMICILE",
        latitude = 45.91,
        longitude = 5.91,
        locationType = ChargeLocation.DOMICILE,
        createdAt = start,
    )

    private fun envelope(schemaVersion: Int = BackupCodec.CURRENT_SCHEMA_VERSION) = BackupEnvelope(
        schemaVersion = schemaVersion,
        exportedAt = end.toString(),
        appVersion = "0.2.2",
        trips = listOf(tripEntity.toBackup(listOf(pointEntity))),
        charges = listOf(chargeEntity.toBackup()),
        chargeSamples = listOf(sampleEntity.toBackup()),
        chargingPlaces = listOf(placeEntity.toBackup()),
        settings = settings.toBackup(),
    )

    @Test
    fun `encode puis decode preserve toutes les donnees`() {
        val original = envelope()
        val decoded = BackupCodec.decode(BackupCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `les mappings restaurants marquent les elements a resynchroniser`() {
        val decoded = BackupCodec.decode(BackupCodec.encode(envelope()))
        val restoredTrip = decoded.trips.single().toEntity()
        val restoredPoints = decoded.trips.single().toPointEntities()
        val restoredCharge = decoded.charges.single().toEntity()
        val restoredSample = decoded.chargeSamples.single().toEntity()
        val restoredPlace = decoded.chargingPlaces.single().toEntity()

        assertEquals(tripEntity.id, restoredTrip.id)
        assertEquals(tripEntity.updatedAt, restoredTrip.updatedAt)
        assertEquals(tripEntity.driverLabel, restoredTrip.driverLabel)
        assertEquals(tripEntity.category, restoredTrip.category)
        assertFalse(restoredTrip.isSynced)
        assertNull(restoredTrip.deletedAt)
        assertEquals(1, restoredPoints.size)
        assertEquals(pointEntity.latitude, restoredPoints.single().latitude, 1e-9)
        assertEquals(pointEntity.altitudeMeters, restoredPoints.single().altitudeMeters)
        assertEquals(chargeEntity.id, restoredCharge.id)
        assertEquals(ChargeLocation.DOMICILE, restoredCharge.locationType)
        assertEquals(chargeEntity.costEur, restoredCharge.costEur)
        assertFalse(restoredCharge.isSynced)
        assertEquals(sampleEntity.chargeId, restoredSample.chargeId)
        assertEquals(sampleEntity.timestamp, restoredSample.timestamp)
        assertEquals(sampleEntity.batteryPct, restoredSample.batteryPct)
        assertEquals(sampleEntity.powerKw!!, restoredSample.powerKw!!, 1e-9)
        assertFalse(restoredSample.isSynced)
        assertEquals(placeEntity.id, restoredPlace.id)
        assertEquals(ChargeLocation.DOMICILE, restoredPlace.locationType)
    }

    @Test
    fun `les reglages sont restaures a l identique`() {
        val decoded = BackupCodec.decode(BackupCodec.encode(envelope()))
        val restored = decoded.settings!!.toUserSettings()
        assertEquals(settings, restored)
    }

    @Test
    fun `l export ne contient aucun secret`() {
        val json = BackupCodec.encode(envelope()).lowercase()
        listOf("password", "mot_de_passe", "token", "secret", "apikey", "api_key").forEach { forbidden ->
            assertFalse("Ne doit pas contenir $forbidden", json.contains(forbidden))
        }
    }

    @Test
    fun `refuse un schema inconnu un json invalide ou vide`() {
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode(BackupCodec.encode(envelope(schemaVersion = 2)))
        }
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode("{ pas du json")
        }
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode("   ")
        }
    }

    @Test
    fun `une ancienne sauvegarde sans points de charge reste lisible`() {
        val legacy = """
            {
              "schemaVersion": 1,
              "exportedAt": "2026-12-24T10:00:00Z",
              "appVersion": "0.2.2"
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(legacy)
        assertTrue(decoded.chargeSamples.isEmpty())
    }

    @Test
    fun `une ancienne sauvegarde sans champs obd reste lisible`() {
        val root = Json.parseToJsonElement(BackupCodec.encode(envelope())).jsonObject
        val currentSettings = root["settings"]!!.jsonObject
        val legacySettings = JsonObject(
            currentSettings.filterKeys { it != "obdEnabled" && it != "obdDeviceMacAddress" },
        )
        val legacyRoot = JsonObject(
            root.toMutableMap().apply { put("settings", legacySettings) },
        )
        val restored = BackupCodec.decode(legacyRoot.toString()).settings!!.toUserSettings()
        assertFalse(restored.obdEnabled)
        assertNull(restored.obdDeviceMacAddress)
    }

    @Test
    fun `refuse une valeur de reglage invalide`() {
        val bad = settings.toBackup().copy(telemetrySource = "INCONNU")
        assertThrows(BackupFormatException::class.java) {
            bad.toUserSettings()
        }
    }
}

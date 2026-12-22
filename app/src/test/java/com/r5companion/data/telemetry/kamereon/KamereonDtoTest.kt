package com.r5companion.data.telemetry.kamereon

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class KamereonDtoTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Test
    fun `parses person accounts with type and status`() {
        val raw = """
            {"accounts":[{"accountId":"acc-sfdc","accountType":"SFDC","accountStatus":"ACTIVE"},
             {"accountId":"acc-my","accountType":"MYRENAULT","accountStatus":"ACTIVE"}]}
        """.trimIndent()

        val response = json.decodeFromString<PersonResponse>(raw)

        val selected = response.accounts.orEmpty()
            .sortedBy { if (it.accountType == "MYRENAULT" && it.accountStatus == "ACTIVE") 0 else 1 }
            .first()
        assertEquals("acc-my", selected.accountId)
    }

    @Test
    fun `parses vehicles response from vehicleLinks`() {
        val raw = """
            {"accountId":"acc-1","country":"FR","vehicleLinks":[{"vin":"VF1AAAA0000000000"}]}
        """.trimIndent()

        val response = json.decodeFromString<VehiclesResponse>(raw)

        assertEquals("VF1AAAA0000000000", response.vehicleLinks?.firstOrNull()?.vin)
    }

    @Test
    fun `parses battery status v2`() {
        val raw = """
            {"data":{"id":"VF1AAAA0000000000","attributes":{
              "batteryLevel":49,"batteryAutonomy":169,"plugStatus":0,
              "chargingStatus":1.0,"chargingInstantaneousPower":27.0
            }}}
        """.trimIndent()

        val response = json.decodeFromString<BatteryStatusResponse>(raw)

        assertEquals(49, response.batteryPct)
        assertEquals(169.0, response.rangeKm)
        assertEquals(1.0, response.chargingStatus)
        assertEquals(27.0, response.chargingPowerKw)
    }

    @Test
    fun `parses cockpit location and hvac from data attributes`() {
        val cockpit = json.decodeFromString<CockpitResponse>(
            """{"data":{"attributes":{"fuelQuantity":0.0,"totalMileage":559}}}""",
        )
        val location = json.decodeFromString<LocationResponse>(
            """{"data":{"attributes":{"gpsLatitude":48.8584,"gpsLongitude":2.2945}}}""",
        )
        val hvac = json.decodeFromString<HvacResponse>(
            """{"data":{"attributes":{"hvacStatus":"off"}}}""",
        )

        assertEquals(559.0, cockpit.odometerKm)
        assertEquals(48.8584, location.latitude)
        assertEquals(2.2945, location.longitude)
        assertEquals("off", hvac.statusCode)
    }

    @Test
    fun `parses flat vehicle details`() {
        val raw = """
            {"vin":"VF1AAAA123987456","brand":{"label":"RENAULT"},
             "model":{"code":"R5","label":"5"},"energy":{"code":"ELEC","label":"ELECTRIC"},
             "engineEnergyType":"ELEC"}
        """.trimIndent()

        val details = json.decodeFromString<VehicleDetailsDto>(raw)

        assertNotNull(details.vin)
        assertEquals("RENAULT", details.brand?.label)
        assertEquals("ELEC", details.energy?.code)
    }
}

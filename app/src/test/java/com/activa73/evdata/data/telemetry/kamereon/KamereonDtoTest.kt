package com.activa73.evdata.data.telemetry.kamereon

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `merges vehicle summary fields missing from details endpoint`() {
        val raw = """
            {"vehicleLinks":[{"vin":"VF1AAAA0000000000","vehicleDetails":{
              "connectivityTechnology":"NONE","easyConnectStore":true,"electrical":true
            }}]}
        """.trimIndent()
        val vehicles = json.decodeFromString<VehiclesResponse>(raw)
        val details = json.decodeFromString<VehicleDetailsDto>(
            """{"vin":"VF1AAAA0000000000","premiumSubscribed":false}""",
        )

        val merged = details.withVehicleSummaryFallback(
            vehicles.vehicleLinks?.firstOrNull()?.vehicleDetails,
        )
        val identity = merged.toIdentityTelemetry()

        assertEquals("NONE", identity.connectivityTechnology)
        assertEquals(true, identity.easyConnectStore)
        assertEquals(true, identity.electrical)
        assertEquals(false, identity.premiumSubscribed)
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
    fun `rejects zero battery level from kamereon`() {
        val raw = """
            {"data":{"id":"VF1AAAA0000000000","attributes":{
              "batteryLevel":0,"batteryAutonomy":0,"chargingStatus":0.0
            }}}
        """.trimIndent()

        val response = json.decodeFromString<BatteryStatusResponse>(raw)

        assertNull(response.batteryPct)
        assertNull(response.toBatteryTelemetry()?.levelPct)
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
        assertEquals(0.0, cockpit.fuelQuantity)
    }

    @Test
    fun `parses extended battery fields and timestamps`() {
        val raw = """
            {"data":{"attributes":{
              "timestamp":"2026-12-22T19:57:34Z",
              "batteryLevel":82,"batteryAutonomy":290,"batteryTemperature":12.5,
              "batteryCapacity":52.0,"batteryAvailableEnergy":42.6,
              "plugStatus":0,"chargingStatus":0.0,"chargingRemainingTime":1,
              "V2L_SystemStatusDisplay":0,
              "chargingStatusLastUpdateDateTime":"2026-12-22T10:54:32Z",
              "chargingRemainingTimeLastUpdateDateTime":"2026-12-22T09:49:29Z"
            }}}
        """.trimIndent()

        val attrs = json.decodeFromString<BatteryStatusResponse>(raw).attributes

        assertEquals(12.5, attrs?.batteryTemperature)
        assertEquals(52.0, attrs?.batteryCapacity)
        assertEquals(42.6, attrs?.batteryAvailableEnergy)
        assertEquals(1, attrs?.chargingRemainingTime)
        assertEquals(0, attrs?.v2lStatusDisplay)
        assertEquals("2026-12-22T19:57:34Z", attrs?.timestamp)
        assertEquals("2026-12-22T10:54:32Z", attrs?.chargingStatusLastUpdate)
    }

    @Test
    fun `parses kcm ev settings and programs`() {
        val raw = """
            {"lastSettingsUpdateTimestamp":"2026-12-16T16:32:24.729Z",
             "delegatedActivated":false,"chargeModeRq":"SCHEDULED",
             "chargeTimeStart":"22:30","chargeDuration":480,
             "preconditioningTemperature":21.0,
             "preconditioningHeatedStrgWheel":false,
             "preconditioningHeatedRightSeat":false,
             "preconditioningHeatedLeftSeat":false,
             "programs":[{"programActivationStatus":true,"programType":"CHARGE",
               "programDepartureTime":"07:30","programActivationMonday":true,
               "programActivationWednesday":true,"programActivationSunday":false}]}
        """.trimIndent()

        val settings = json.decodeFromString<EvSettingsResponse>(raw)

        assertEquals("SCHEDULED", settings.chargeModeRq)
        assertEquals(480, settings.chargeDuration)
        assertEquals(21.0, settings.preconditioningTemperature)
        val program = settings.programs?.first()
        assertEquals("CHARGE", program?.programType)
        assertEquals(true, program?.monday)
        assertEquals(true, program?.wednesday)
        assertEquals(false, program?.sunday)
    }

    @Test
    fun `parses kcm soc levels`() {
        val raw = """
            {"lastEnergyUpdateTimestamp":"2026-12-22T16:18:44Z","socMin":20,"socTarget":100}
        """.trimIndent()

        val soc = json.decodeFromString<EvSocLevelsResponse>(raw)

        assertEquals(20, soc.socMin)
        assertEquals(100, soc.socTarget)
        assertEquals("2026-12-22T16:18:44Z", soc.lastEnergyUpdateTimestamp)
    }

    @Test
    fun `parses contracts list`() {
        val raw = """
            [{"code":"15303","type":"CONNECTED_SERVICES","description":"pack connectivité",
              "status":"ACTIVE","statusLabel":"Actif","startDate":"2026-12-17",
              "endDate":"2029-12-17","durationMonths":36,"connectivityType":"DIG"}]
        """.trimIndent()

        val contracts = json.decodeFromString<List<VehicleContractDto>>(raw)

        assertEquals(1, contracts.size)
        assertEquals("pack connectivité", contracts.first().description)
        assertEquals("Actif", contracts.first().statusLabel)
        assertEquals(36, contracts.first().durationMonths)
    }

    @Test
    fun `maps contract mileage conditions`() {
        val raw = """
            [{"code":"BatteryWarranty","type":"WARRANTY","description":"Garantie batterie",
              "conditions":[
                {"endDate":"2034-12-17","maximumMileage":160000,"mileageUnit":"km","unlimitedMileage":false},
                {"endDate":"2034-12-17","maximumMileage":160000,"mileageUnit":"km","unlimitedMileage":false}
              ]},
             {"code":"ManufacturerWarranty","type":"WARRANTY","description":"Garantie fabricant",
              "conditions":[{"endDate":"2028-12-17","unlimitedMileage":true,"mileageUnit":"km"}]}]
        """.trimIndent()

        val contracts = json.decodeFromString<List<VehicleContractDto>>(raw).toContractsTelemetry()

        val battery = contracts.first { it.code == "BatteryWarranty" }
        assertEquals(2, battery.conditions.size)
        assertEquals(160000, battery.conditions.first().maximumMileageKm)
        assertEquals(false, battery.conditions.first().unlimitedMileage)
        assertEquals("km", battery.conditions.first().mileageUnit)
        val manufacturer = contracts.first { it.code == "ManufacturerWarranty" }
        assertEquals(true, manufacturer.conditions.first().unlimitedMileage)
    }

    @Test
    fun `parses flat vehicle details`() {
        val raw = """
            {"vin":"VF1AAAA123987456","registrationNumber":"AB-123-CD",
             "brand":{"label":"RENAULT"},"model":{"code":"R5","label":"5"},
             "energy":{"code":"ELEC","label":"ELECTRIC"},
             "batteryType":"NMC","engineEnergyType":"ELEC",
             "connectivityTechnology":"NONE","electrical":true,"premiumSubscribed":false}
        """.trimIndent()

        val details = json.decodeFromString<VehicleDetailsDto>(raw)

        assertNotNull(details.vin)
        assertEquals("AB-123-CD", details.registrationNumber)
        assertEquals("RENAULT", details.brand?.label)
        assertEquals("ELEC", details.energy?.code)
        assertEquals("NMC", details.batteryType)
        assertEquals("NONE", details.connectivityTechnology)
        assertEquals(true, details.electrical)
        assertEquals(false, details.premiumSubscribed)
    }
}

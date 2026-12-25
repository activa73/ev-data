package com.activa73.evdata.data.repository

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.ChargingPlace
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChargeCategoryPolicyTest {

    private val start = Instant.parse("2026-12-23T18:00:00Z")

    private fun charge(
        id: String,
        latitude: Double? = 45.9,
        longitude: Double? = 6.1,
        locationType: ChargeLocation = ChargeLocation.EXTERIEUR,
        locationName: String? = null,
        duplicateOf: String? = null,
    ) = Charge(
        id = id,
        vehicleProfileId = "r5",
        vehicleProfileName = "R5",
        batteryCapacityKwh = 52.0,
        startTime = start,
        latitude = latitude,
        longitude = longitude,
        locationType = locationType,
        locationName = locationName,
        duplicateOf = duplicateOf,
    )

    @Test
    fun `canonicalise le type selon le nom et ignore EXTERIEUR`() {
        assertEquals(
            ChargeCategory(ChargeLocation.DOMICILE, "DOMICILE"),
            ChargeCategoryPolicy.categoryOf(ChargeLocation.EXTERIEUR, "domicile"),
        )
        assertEquals(
            ChargeCategory(ChargeLocation.TRAVAIL, "TRAVAIL"),
            ChargeCategoryPolicy.categoryOf(ChargeLocation.TRAVAIL, null),
        )
        assertEquals(
            ChargeCategory(ChargeLocation.EXTERIEUR, "Bureau"),
            ChargeCategoryPolicy.categoryOf(ChargeLocation.EXTERIEUR, "Bureau"),
        )
        assertNull(ChargeCategoryPolicy.categoryOf(ChargeLocation.EXTERIEUR, null))
        assertNull(ChargeCategoryPolicy.categoryOf(ChargeLocation.EXTERIEUR, "EXTERIEUR"))
    }

    @Test
    fun `categorise selon une recharge proche deja categorisee`() {
        val resolved = ChargeCategoryPolicy.resolve(
            latitude = 45.9005,
            longitude = 6.1005,
            charges = listOf(
                charge(
                    id = "home-prev",
                    locationType = ChargeLocation.DOMICILE,
                    locationName = "DOMICILE",
                ),
                charge(id = "current", locationName = null),
            ),
            places = emptyList(),
        )
        assertEquals(ChargeCategory(ChargeLocation.DOMICILE, "DOMICILE"), resolved)
    }

    @Test
    fun `ignore une recharge hors du rayon de 150 m et les doublons`() {
        val far = charge(
            id = "far",
            latitude = 45.92,
            longitude = 6.12,
            locationType = ChargeLocation.DOMICILE,
        )
        val duplicate = charge(
            id = "dup",
            locationType = ChargeLocation.DOMICILE,
            duplicateOf = "home",
        )
        assertNull(
            ChargeCategoryPolicy.resolve(
                latitude = 45.9,
                longitude = 6.1,
                charges = listOf(far, duplicate),
                places = emptyList(),
            ),
        )
    }

    @Test
    fun `utilise les lieux de recharge categorises en secours`() {
        val place = ChargingPlace(
            id = "work-place",
            name = "TRAVAIL",
            latitude = 45.9,
            longitude = 6.1,
            locationType = ChargeLocation.TRAVAIL,
        )
        val resolved = ChargeCategoryPolicy.resolve(
            latitude = 45.9002,
            longitude = 6.1002,
            charges = emptyList(),
            places = listOf(place),
        )
        assertEquals(ChargeCategory(ChargeLocation.TRAVAIL, "TRAVAIL"), resolved)
    }

    @Test
    fun `prefere la recharge categorisee a un lieu non categorise`() {
        val resolved = ChargeCategoryPolicy.resolve(
            latitude = 45.9,
            longitude = 6.1,
            charges = listOf(
                charge(
                    id = "home",
                    latitude = 45.9001,
                    longitude = 6.1001,
                    locationType = ChargeLocation.DOMICILE,
                ),
            ),
            places = listOf(
                ChargingPlace(
                    id = "unknown-place",
                    name = null,
                    latitude = 45.9,
                    longitude = 6.1,
                    locationType = ChargeLocation.EXTERIEUR,
                ),
            ),
        )
        assertEquals(ChargeCategory(ChargeLocation.DOMICILE, "DOMICILE"), resolved)
    }
}

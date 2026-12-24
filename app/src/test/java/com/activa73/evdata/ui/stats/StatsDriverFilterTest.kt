package com.activa73.evdata.ui.stats

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.ui.charges.ChargeLocationFilter
import com.activa73.evdata.ui.charges.chargeLocationOptionsFromCharges
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsDriverFilterTest {

    private fun at(minute: Int): Instant = Instant.fromEpochMilliseconds(1_800_000_000_000 + minute * 60_000L)

    private fun trip(id: String, driver: String?): Trip = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "r5-52",
            vehicleProfileName = "R5 52",
            batteryCapacityKwh = 52.0,
            startTime = at(0),
            endTime = at(30),
            driverLabel = driver,
        ),
        metrics = TripMetrics(distanceKm = 10.0, durationSec = 600L),
    )

    private fun charge(id: String, driver: String?, locationName: String? = null): Charge = Charge(
        id = id,
        vehicleProfileId = "r5-52",
        vehicleProfileName = "R5 52",
        batteryCapacityKwh = 52.0,
        startTime = at(0),
        endTime = at(60),
        locationType = ChargeLocation.DOMICILE,
        locationName = locationName,
        driverLabel = driver,
    )

    @Test
    fun `les options listent Tous les conducteurs tries et Non renseigne`() {
        val options = driverFilterOptions(
            trips = listOf(
                trip("t1", "Julie"),
                trip("t2", null),
                trip("t3", "Cyprien"),
                trip("t4", "  "),
            ),
            charges = listOf(
                charge("c1", "cyprien"),
                charge("c2", "Julie"),
            ),
        )
        assertEquals(
            listOf("Tous", "Cyprien", "Julie", "Non renseigné"),
            options.map { it.label },
        )
        assertTrue(options.any { it.filter == DriverFilter.Tous })
        assertTrue(options.any { it.filter == DriverFilter.Named("Cyprien") })
        assertTrue(options.any { it.filter == DriverFilter.NonRenseigne })
    }

    @Test
    fun `les options sont reduites a Tous sans donnees`() {
        val options = driverFilterOptions(emptyList(), emptyList())
        assertEquals(listOf("Tous"), options.map { it.label })
    }

    @Test
    fun `le filtre nomme conserve les trajets et recharges du conducteur`() {
        val trips = listOf(trip("t1", "Julie"), trip("t2", "Cyprien"), trip("t3", null))
        val charges = listOf(charge("c1", "julie"), charge("c2", "Cyprien"), charge("c3", null))

        val filtered = filterStatsData(trips, charges, DriverFilter.Named("Julie"))

        assertEquals(listOf("t1"), filtered.trips.map { it.summary.id })
        assertEquals(listOf("c1"), filtered.charges.map { it.id })
        assertFalse(filtered.trips.any { it.summary.id == "t2" })
        assertFalse(filtered.charges.any { it.id == "c2" })
    }

    @Test
    fun `le filtre Non renseigne garde uniquement les entrees sans etiquette`() {
        val trips = listOf(trip("t1", "Julie"), trip("t2", null), trip("t3", "  "))
        val charges = listOf(charge("c1", "Julie"), charge("c2", ""))

        val filtered = filterStatsData(trips, charges, DriverFilter.NonRenseigne)

        assertEquals(listOf("t2", "t3"), filtered.trips.map { it.summary.id })
        assertEquals(listOf("c2"), filtered.charges.map { it.id })
    }

    @Test
    fun `le filtre Tous conserve toutes les donnees`() {
        val trips = listOf(trip("t1", "Julie"), trip("t2", null))
        val charges = listOf(charge("c1", "Cyprien"), charge("c2", null))

        val filtered = filterStatsData(trips, charges, DriverFilter.Tous)

        assertEquals(trips, filtered.trips)
        assertEquals(charges, filtered.charges)
    }

    @Test
    fun `les options de lieu de charge sont triees et dedoublonnees`() {
        val options = chargeLocationOptionsFromCharges(
            listOf(
                charge("c1", null, "TRAVAIL"),
                charge("c2", null, "DOMICILE"),
                charge("c3", null, "travail"),
                charge("c4", null, "AUTRE"),
                charge("c5", null, null),
            ),
        )
        assertEquals(
            listOf("Tous", "DOMICILE", "TRAVAIL", "AUTRE", "Non catégorisée"),
            options.map { it.label },
        )
    }

    @Test
    fun `le filtre lieu de charge ne filtre que les recharges`() {
        val trips = listOf(trip("t1", "Julie"), trip("t2", null))
        val charges = listOf(
            charge("c1", "Julie", "DOMICILE"),
            charge("c2", "Julie", "TRAVAIL"),
            charge("c3", null, "domicile"),
            charge("c4", null, null),
        )

        val filtered = filterStatsData(
            trips,
            charges,
            DriverFilter.Tous,
            ChargeLocationFilter.Named("DOMICILE"),
        )

        assertEquals(trips, filtered.trips)
        assertEquals(listOf("c1", "c3"), filtered.charges.map { it.id })
    }

    @Test
    fun `le filtre lieu Non categorisee garde les recharges sans categorie`() {
        val charges = listOf(
            charge("c1", "Julie", "DOMICILE"),
            charge("c2", "Julie", null),
        )

        val filtered = filterStatsData(
            emptyList(),
            charges,
            DriverFilter.Tous,
            ChargeLocationFilter.NonCategorisee,
        )

        assertEquals(listOf("c2"), filtered.charges.map { it.id })
    }

    @Test
    fun `conductor et lieu de charge se combinent`() {
        val trips = listOf(trip("t1", "Julie"), trip("t2", "Cyprien"))
        val charges = listOf(
            charge("c1", "Julie", "DOMICILE"),
            charge("c2", "Julie", "TRAVAIL"),
            charge("c3", "Cyprien", "DOMICILE"),
        )

        val filtered = filterStatsData(
            trips,
            charges,
            DriverFilter.Named("Julie"),
            ChargeLocationFilter.Named("DOMICILE"),
        )

        assertEquals(listOf("t1"), filtered.trips.map { it.summary.id })
        assertEquals(listOf("c1"), filtered.charges.map { it.id })
    }
}

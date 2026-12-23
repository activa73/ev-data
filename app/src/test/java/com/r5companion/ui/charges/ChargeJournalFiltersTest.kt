package com.r5companion.ui.charges

import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.usecase.Period
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class ChargeJournalFiltersTest {

    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-23T11:00:00Z")

    private fun item(
        id: String,
        start: String,
        locationName: String?,
        energyKwh: Double,
        costEur: Double,
        isSimulation: Boolean = false,
        locationType: ChargeLocation = ChargeLocation.EXTERIEUR,
    ) = ChargeItem(
        charge = Charge(
            id = id,
            vehicleProfileId = "profile",
            vehicleProfileName = "R5",
            batteryCapacityKwh = 52.0,
            startTime = Instant.parse(start),
            locationType = locationType,
            locationName = locationName,
            energyAddedKwh = energyKwh,
            costEur = costEur,
        ),
        address = "Adresse",
        isSimulation = isSimulation,
    )

    private val homeCurrent = item("home", "2026-12-22T21:00:00Z", "DOMICILE", 20.0, 4.0, locationType = ChargeLocation.DOMICILE)
    private val workCurrent = item("work", "2026-12-23T09:00:00Z", "TRAVAIL", 30.0, 6.0, locationType = ChargeLocation.TRAVAIL)
    private val uncategorizedOld = item("old", "2026-11-15T14:00:00Z", null, 10.0, 2.0)
    private val simulationHome = item("sim-home", "2026-12-21T21:00:00Z", "DOMICILE", 15.0, 3.0, isSimulation = true, locationType = ChargeLocation.DOMICILE)

    @Test
    fun `filters charges by location name ignoring case and uncategorized`() {
        val items = listOf(homeCurrent, workCurrent, uncategorizedOld, simulationHome)

        assertEquals(
            listOf("home", "sim-home"),
            filterChargeItems(items, Period.TOUT, ChargeLocationFilter.Named("domicile"), now, zone)
                .map { it.charge.id },
        )
        assertEquals(
            listOf("old"),
            filterChargeItems(items, Period.TOUT, ChargeLocationFilter.NonCategorisee, now, zone)
                .map { it.charge.id },
        )
    }

    @Test
    fun `period filter excludes older charges`() {
        val items = listOf(homeCurrent, workCurrent, uncategorizedOld, simulationHome)

        assertEquals(
            listOf("home", "work", "sim-home"),
            filterChargeItems(items, Period.MOIS, ChargeLocationFilter.Tous, now, zone)
                .map { it.charge.id },
        )
    }

    @Test
    fun `location options list home work and uncategorized in order`() {
        val options = chargeLocationOptions(
            listOf(workCurrent, uncategorizedOld, homeCurrent, simulationHome),
        )

        assertEquals(
            listOf("Tous", "DOMICILE", "TRAVAIL", "Non catégorisée"),
            options.map { it.label },
        )
    }

    @Test
    fun `totals ignore simulations and sum energy and cost`() {
        val totals = chargeJournalTotals(
            listOf(homeCurrent, workCurrent, uncategorizedOld, simulationHome),
        )

        assertEquals(3, totals.chargeCount)
        assertEquals(60.0, totals.energyKwh, 1e-9)
        assertEquals(12.0, totals.costEur, 1e-9)
    }
}

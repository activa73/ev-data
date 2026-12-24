package com.activa73.evdata.ui.stats

import com.activa73.evdata.domain.usecase.Period
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PeriodNavigationTest {

    private val date = LocalDate.of(2026, 12, 23)

    @Test
    fun `shifts week month and year in both directions`() {
        assertEquals(
            LocalDate.of(2026, 12, 16),
            shiftReferenceDate(Period.SEMAINE, date, -1),
        )
        assertEquals(
            LocalDate.of(2026, 12, 30),
            shiftReferenceDate(Period.SEMAINE, date, 1),
        )
        assertEquals(
            LocalDate.of(2026, 11, 23),
            shiftReferenceDate(Period.MOIS, date, -1),
        )
        assertEquals(
            LocalDate.of(2027, 1, 23),
            shiftReferenceDate(Period.MOIS, date, 1),
        )
        assertEquals(
            LocalDate.of(2025, 12, 23),
            shiftReferenceDate(Period.ANNEE, date, -1),
        )
        assertEquals(
            LocalDate.of(2027, 12, 23),
            shiftReferenceDate(Period.ANNEE, date, 1),
        )
        assertEquals(date, shiftReferenceDate(Period.TOUT, date, 1))
    }

    @Test
    fun `formats navigation labels in french`() {
        assertEquals("21 – 27 déc. 2026", periodNavigationLabel(Period.SEMAINE, date))
        assertEquals("Décembre 2026", periodNavigationLabel(Period.MOIS, date))
        assertEquals("2026", periodNavigationLabel(Period.ANNEE, date))
        assertEquals(
            "28 déc. 2026 – 3 janv. 2027",
            periodNavigationLabel(Period.SEMAINE, LocalDate.of(2026, 12, 31)),
        )
        assertEquals("Total", periodNavigationLabel(Period.TOUT, date))
    }
}

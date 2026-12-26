package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.repository.CsvFileWriter
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ExportWorkbookUseCaseTest {

    @Test
    fun `creates an xlsx workbook with trips and charges in separate sheets`() {
        val writer = CapturingWriter()
        val useCase = ExportWorkbookUseCase(writer)
        val start = Instant.parse("2026-12-26T10:00:00Z")
        val trip = Trip(
            summary = TripSummary(
                id = "trip-1",
                vehicleProfileId = "p1",
                vehicleProfileName = "R5 52 kWh",
                batteryCapacityKwh = 52.0,
                startTime = start,
                endTime = Instant.parse("2026-12-26T10:30:00Z"),
                category = "PRO",
                driverLabel = "Julie",
            ),
            metrics = TripMetrics(
                distanceKm = 12.5,
                durationSec = 1800,
                energyConsumedKwh = 2.5,
                regeneratedKwh = 0.4,
                consumptionKwh100Km = 20.0,
                estimatedCostEur = 1.23,
                avgBatteryTemperatureC = 18.5,
                avgCabinTemperatureC = 21.0,
            ),
        )
        val charge = Charge(
            id = "charge-1",
            vehicleProfileId = "p1",
            vehicleProfileName = "R5 52 kWh",
            batteryCapacityKwh = 52.0,
            startTime = start,
            endTime = Instant.parse("2026-12-26T11:15:00Z"),
            locationType = ChargeLocation.DOMICILE,
            energyAddedKwh = 7.8,
            avgPowerKw = 3.2,
            costEur = 1.56,
        )

        val export = useCase(listOf(trip), listOf(charge))

        assertTrue(export.fileName.endsWith(".xlsx"))
        assertEquals(export.fileName, writer.name)
        assertNotNull(writer.bytes)
        val entries = unzip(writer.bytes!!)
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))

        val workbook = entries.getValue("xl/workbook.xml")
        assertTrue(workbook.contains("""name="Trajets""""))
        assertTrue(workbook.contains("""name="Recharges""""))

        val tripsSheet = entries.getValue("xl/worksheets/sheet1.xml")
        assertTrue(tripsSheet.contains("distance_km"))
        assertTrue(tripsSheet.contains("conducteur"))
        assertTrue(tripsSheet.contains("cout_eur"))
        assertTrue(tripsSheet.contains("temp_batterie_moy_c"))
        assertTrue(tripsSheet.contains("temp_habitacle_moy_c"))
        assertTrue(tripsSheet.contains("R5 52 kWh"))
        assertTrue(tripsSheet.contains("PRO"))
        assertTrue(tripsSheet.contains("Julie"))
        assertTrue(tripsSheet.contains("<v>1.23</v>"))
        assertTrue(tripsSheet.contains("<v>18.5</v>"))
        assertTrue(tripsSheet.contains("<v>21.0</v>"))
        assertTrue(tripsSheet.contains("<v>12.5</v>"))

        val chargesSheet = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(chargesSheet.contains("kwh_ajoutes"))
        assertTrue(chargesSheet.contains("DOMICILE"))
        assertTrue(chargesSheet.contains("<v>7.8</v>"))
        assertTrue(chargesSheet.contains("<v>1.56</v>"))
    }

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = ByteArrayOutputStream()
                zip.copyTo(out)
                result[entry.name] = out.toString(Charsets.UTF_8.name())
                zip.closeEntry()
            }
        }
        return result
    }

    private class CapturingWriter : CsvFileWriter {
        var name: String? = null
        var bytes: ByteArray? = null

        override fun write(name: String, content: String): String {
            this.name = name
            this.bytes = content.toByteArray(Charsets.UTF_8)
            return "/tmp/$name"
        }

        override fun writeBytes(name: String, bytes: ByteArray): String {
            this.name = name
            this.bytes = bytes
            return "/tmp/$name"
        }
    }
}

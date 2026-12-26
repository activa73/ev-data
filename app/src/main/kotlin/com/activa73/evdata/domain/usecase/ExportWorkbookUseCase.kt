package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.repository.CsvFileWriter
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject

data class WorkbookExport(
    val path: String,
    val fileName: String,
)

/** Génère un classeur Excel .xlsx avec deux onglets : Trajets et Recharges. */
class ExportWorkbookUseCase @Inject constructor(
    private val writer: CsvFileWriter,
) {
    operator fun invoke(trips: List<Trip>, charges: List<Charge>): WorkbookExport {
        val tripsSheet: List<List<Any?>> = listOf(
            listOf<Any?>(
                "date", "profil", "distance_km", "duree_s", "conso_kwh_100km",
                "energie_kwh", "energie_recuperee_kwh", "categorie", "conducteur", "cout_eur",
                "temp_batterie_moy_c", "temp_habitacle_moy_c",
            ),
        ) + trips.map { trip ->
            val energy = resolveTripEnergy(trip)
            listOf<Any?>(
                trip.summary.startTime.toString(),
                trip.summary.vehicleProfileName,
                trip.metrics.distanceKm,
                trip.metrics.durationSec,
                energy.consumptionKwh100Km,
                energy.grossTractionKwh,
                energy.recoveredKwh,
                trip.summary.category,
                trip.summary.driverLabel ?: "",
                trip.metrics.estimatedCostEur,
                trip.metrics.avgBatteryTemperatureC,
                trip.metrics.avgCabinTemperatureC,
            )
        }

        val chargesSheet: List<List<Any?>> = listOf(
            listOf<Any?>(
                "debut", "fin", "lieu", "profil", "kwh_ajoutes", "puissance_moy_kw", "cout_eur",
            ),
        ) + charges.map { charge ->
            listOf<Any?>(
                charge.startTime.toString(),
                charge.endTime?.toString() ?: "",
                charge.locationType.name,
                charge.vehicleProfileName,
                charge.energyAddedKwh,
                charge.avgPowerKw,
                charge.costEur,
            )
        }

        val bytes = buildWorkbook(
            sheets = listOf(
                "Trajets" to tripsSheet,
                "Recharges" to chargesSheet,
            ),
        )
        val fileName = "ev-data-export-${
            LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        }.xlsx"
        return WorkbookExport(
            path = writer.writeBytes(fileName, bytes),
            fileName = fileName,
        )
    }

    private fun buildWorkbook(sheets: List<Pair<String, List<List<Any?>>>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.writeEntry("[Content_Types].xml", contentTypesXml())
            zip.writeEntry("_rels/.rels", rootRelsXml())
            zip.writeEntry("xl/workbook.xml", workbookXml(sheets))
            zip.writeEntry("xl/_rels/workbook.xml.rels", workbookRelsXml())
            zip.writeEntry("xl/styles.xml", stylesXml())
            sheets.forEachIndexed { index, (_, rows) ->
                zip.writeEntry(
                    "xl/worksheets/sheet${index + 1}.xml",
                    worksheetXml(rows),
                )
            }
        }
        return out.toByteArray()
    }

    private fun ZipOutputStream.writeEntry(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun contentTypesXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
            """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
            """<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
            """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
            """</Types>"""

    private fun rootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun workbookXml(sheets: List<Pair<String, List<List<Any?>>>>): String {
        val sheetEntries = sheets.mapIndexed { index, (name, _) ->
            """<sheet name="${escapeXml(name)}" sheetId="${index + 1}" r:id="rId${index + 1}"/>"""
        }.joinToString("")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" """ +
            """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""" +
            """<sheets>$sheetEntries</sheets></workbook>"""
    }

    private fun workbookRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
            """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>""" +
            """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
            """</Relationships>"""

    private fun stylesXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
            """<fills count="2"><fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs>""" +
            """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
            """</styleSheet>"""

    private fun worksheetXml(rows: List<List<Any?>>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rowIndex, row ->
            val rowNumber = rowIndex + 1
            append("""<row r="$rowNumber">""")
            row.forEachIndexed { columnIndex, value ->
                val ref = "${columnLetter(columnIndex)}$rowNumber"
                val style = if (rowIndex == 0) """ s="1"""" else ""
                when (value) {
                    is Int, is Long -> append("""<c r="$ref"$style><v>$value</v></c>""")
                    is Double -> if (value.isFinite()) {
                        append("""<c r="$ref"$style><v>$value</v></c>""")
                    } else {
                        append("""<c r="$ref"$style/>""")
                    }
                    is Float -> if (value.isFinite()) {
                        append("""<c r="$ref"$style><v>$value</v></c>""")
                    } else {
                        append("""<c r="$ref"$style/>""")
                    }
                    null -> append("""<c r="$ref"$style/>""")
                    else -> append(
                        """<c r="$ref" t="inlineStr"$style><is><t>${escapeXml(value.toString())}</t></is></c>""",
                    )
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun columnLetter(index: Int): String {
        var value = index
        val result = StringBuilder()
        while (value >= 0) {
            result.insert(0, ('A' + (value % 26)))
            value = value / 26 - 1
        }
        return result.toString()
    }

    private fun escapeXml(raw: String): String {
        val cleaned = buildString {
            raw.forEach { char ->
                if (char == '\t' || char == '\n' || char == '\r' || char >= ' ') {
                    append(char)
                }
            }
        }
        return cleaned
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}

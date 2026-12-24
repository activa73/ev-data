package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.repository.CsvFileWriter
import javax.inject.Inject

data class CsvFiles(val tripsPath: String, val chargesPath: String)

/** CSV compatible Excel (séparateur ';', chaînes échappées, encodage UTF-8). */
class ExportCsvUseCase @Inject constructor(
    private val writer: CsvFileWriter,
) {
    operator fun invoke(trips: List<Trip>, charges: List<Charge>): CsvFiles {
        val tripsCsv = buildString {
            appendLine("date;profil;distance_km;duree_s;conso_kwh_100km;energie_kwh;energie_recuperee_kwh;categorie")
            trips.forEach { trip ->
                val energy = resolveTripEnergy(trip)
                listOf(
                    trip.summary.startTime.toString(),
                    trip.summary.vehicleProfileName,
                    trip.metrics.distanceKm,
                    trip.metrics.durationSec,
                    energy.consumptionKwh100Km ?: "",
                    energy.grossTractionKwh ?: "",
                    energy.recoveredKwh ?: "",
                    trip.summary.category,
                ).joinToString(";") { escape(it) }.let(::appendLine)
            }
        }

        val chargesCsv = buildString {
            appendLine("debut;fin;lieu;profil;kwh_ajoutes;puissance_moy_kw;cout_eur")
            charges.forEach { charge ->
                listOf(
                    charge.startTime.toString(),
                    charge.endTime?.toString() ?: "",
                    charge.locationType.name,
                    charge.vehicleProfileName,
                    charge.energyAddedKwh ?: "",
                    charge.avgPowerKw ?: "",
                    charge.costEur ?: "",
                ).joinToString(";") { escape(it) }.let(::appendLine)
            }
        }

        return CsvFiles(
            tripsPath = writer.write("trajets.csv", tripsCsv),
            chargesPath = writer.write("recharges.csv", chargesCsv),
        )
    }

    private fun escape(value: Any): String {
        val text = value.toString()
        return if (text.contains(';') || text.contains('"') || text.contains('\n')) {
            "\"${text.replace("\"", "\"\"")}\""
        } else {
            text
        }
    }
}

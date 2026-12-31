package com.activa73.evdata.data.telemetry.obd

/**
 * Registre unique des DIDs OBD2 utilisés par EV Data.
 *
 * Référence épinglée : `bchaintreuil/renault-5-e-tech-obd`
 * commit `ea656e83665bd3220822ccefd25b4c9c0f3468b5`
 * (`docs/fr/04-findings.md` + `data/pids-29bit.csv`, licences CC-BY-SA 4.0 / MIT).
 *
 * Chaque entrée porte son statut (`CONFIRME` / `PROBABLE`), sa confiance upstream,
 * son unité et sa référence. Les DIDs `PROBABLE` restent hors profils de production.
 */
object ObdPidRegistry {

    const val UPSTREAM_COMMIT = "ea656e83665bd3220822ccefd25b4c9c0f3468b5"
    const val UPSTREAM_REPOSITORY = "bchaintreuil/renault-5-e-tech-obd"

    private const val PREFIX = "$UPSTREAM_REPOSITORY@${UPSTREAM_COMMIT}"

    private fun ref(section: String, csv: String): String =
        "$PREFIX docs/fr/04-findings.md#$section; data/pids-29bit.csv ($csv)"

    private val allProduction = setOf(
        ObdPollGroup.DRIVE_FAST,
        ObdPollGroup.DRIVE_SLOW,
        ObdPollGroup.CHARGE,
    )
    private val driveSlow = setOf(ObdPollGroup.DRIVE_SLOW)
    private val driveFastSlow = setOf(ObdPollGroup.DRIVE_FAST, ObdPollGroup.DRIVE_SLOW)
    private val driveFastCharge = setOf(ObdPollGroup.DRIVE_FAST, ObdPollGroup.CHARGE)
    private val driveSlowCharge = setOf(ObdPollGroup.DRIVE_SLOW, ObdPollGroup.CHARGE)
    private val charge = setOf(ObdPollGroup.CHARGE)
    private val diagOnly = setOf(ObdPollGroup.DIAG_ONLY)

    private fun pid(
        ecu: ObdEcu,
        did: Int,
        length: Int,
        status: ObdPidStatus,
        confidence: Int,
        unit: String?,
        label: String,
        pollGroups: Set<ObdPollGroup>,
        csv: String,
        section: String,
        guard: String? = null,
        decoder: (List<Int>) -> Double,
    ) = ObdPid(
        ecu = ecu,
        did = did,
        expectedLengthBytes = length,
        status = status,
        confidence = confidence,
        unit = unit,
        labelFr = label,
        upstreamRef = ref(section, csv),
        pollGroups = pollGroups,
        mappingGuard = guard,
        decoder = decoder,
    )

    private fun confirmed(
        ecu: ObdEcu,
        did: Int,
        length: Int,
        confidence: Int,
        unit: String?,
        label: String,
        pollGroups: Set<ObdPollGroup>,
        csv: String,
        section: String,
        guard: String? = null,
        decoder: (List<Int>) -> Double,
    ) = pid(
        ecu, did, length, ObdPidStatus.CONFIRME, confidence, unit, label,
        pollGroups, csv, section, guard, decoder,
    )

    private fun probable(
        ecu: ObdEcu,
        did: Int,
        length: Int,
        confidence: Int,
        unit: String?,
        label: String,
        pollGroups: Set<ObdPollGroup>,
        csv: String,
        section: String,
        guard: String? = null,
        decoder: (List<Int>) -> Double,
    ) = pid(
        ecu, did, length, ObdPidStatus.PROBABLE, confidence, unit, label,
        pollGroups, csv, section, guard, decoder,
    )

    /** Ordre : superviseur `DA` (éveil en tête), puis `DB`, `DD`, `2D`. */
    val pids: List<ObdPid> = listOf(
        // --- Superviseur DA ---
        confirmed(
            ObdEcu.DA, 0x012C, 1, 4, null, "État d'éveil du véhicule (0/1/3)",
            setOf(ObdPollGroup.WAKE), "identified/4/measured", "superviseur-da",
        ) { ObdBytes.u8(it).toDouble() },
        confirmed(
            ObdEcu.DA, 0x01F0, 2, 5, "km/h", "Vitesse véhicule",
            driveFastSlow, "identified/5/measured", "conduite",
        ) { ObdBytes.u16(it) / 100.0 },
        confirmed(
            ObdEcu.DA, 0x3050, 1, 5, null, "Charge active (0/1)",
            allProduction, "identified/5/measured", "recharge-en-cours",
        ) { ObdBytes.u8(it).toDouble() },
        confirmed(
            ObdEcu.DA, 0x305A, 1, 5, null, "Prise branchée (0 aucune, 1 AC, 2 DC)",
            allProduction, "identified/5/measured", "recharge-en-cours",
        ) { ObdBytes.u8(it).toDouble() },
        confirmed(
            ObdEcu.DA, 0x3088, 1, 5, null, "Charge rapide active (0/1)",
            charge, "identified/5/measured", "recharge-en-cours",
        ) { ObdBytes.u8(it).toDouble() },
        probable(
            ObdEcu.DA, 0x3087, 1, 4, null, "Charge alternative active (0/1)",
            diagOnly, "probable/4/measured", "recharge-en-cours",
            guard = "DID probable : hors profils de production, diagnostic local uniquement",
        ) { ObdBytes.u8(it).toDouble() },
        confirmed(
            ObdEcu.DA, 0xF4B3, 19, 4, "kW", "Puissance de charge réelle de la batterie",
            charge, "identified/4/measured", "recharge-en-cours",
        ) { ObdBytes.u16(it, 1) / 20.0 },
        confirmed(
            ObdEcu.DA, 0xF4A6, 4, 5, "km", "Odomètre (repli superviseur)",
            driveSlow, "identified/5/measured", "conduite",
        ) { ObdBytes.u32(it) / 10.0 },
        confirmed(
            ObdEcu.DA, 0x3048, 2, 5, "kW", "Puissance de charge prévue ou permise",
            diagOnly, "identified/5/measured", "recharge-en-cours",
            guard = "Ne jamais mapper vers chargingPowerKw : puissance prévue/permise, pas reçue",
        ) { ObdBytes.u16(it).toDouble() },

        // --- BMS DB ---
        confirmed(
            ObdEcu.DB, 0x9002, 2, 5, "%", "Charge utilisateur",
            allProduction, "identified/5/measured", "bms-db",
        ) { ObdBytes.u16(it) * 0.01 },
        confirmed(
            ObdEcu.DB, 0x9001, 2, 5, "%", "Charge réelle du pack",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { (ObdBytes.u16(it) - 300) * 0.01 },
        confirmed(
            ObdEcu.DB, 0x9005, 2, 5, "V", "Tension du pack",
            allProduction, "identified/5/measured", "bms-db",
        ) { ObdBytes.u16(it) / 10.0 },
        confirmed(
            ObdEcu.DB, 0x9284, 4, 5, "A", "Courant du pack (positif en décharge)",
            driveFastCharge, "identified/5/measured", "bms-db",
        ) { -(ObdBytes.s32(it).toDouble()) / 1000.0 },
        confirmed(
            ObdEcu.DB, 0x9007, 2, 5, "V", "Tension de la cellule la plus haute",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { ObdBytes.u16(it) / 1024.0 },
        confirmed(
            ObdEcu.DB, 0x9009, 2, 5, "V", "Tension de la cellule la plus basse",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { ObdBytes.u16(it) / 1024.0 },
        confirmed(
            ObdEcu.DB, 0x9012, 2, 5, "°C", "Température moyenne de la batterie",
            allProduction, "identified/5/measured", "bms-db",
        ) { (ObdBytes.u16(it) - 640) * 0.0625 },
        confirmed(
            ObdEcu.DB, 0x9013, 2, 5, "°C", "Température la plus basse de la batterie",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { (ObdBytes.u16(it) - 640) * 0.0625 },
        confirmed(
            ObdEcu.DB, 0x9014, 2, 5, "°C", "Température la plus haute de la batterie",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { (ObdBytes.u16(it) - 640) * 0.0625 },
        confirmed(
            ObdEcu.DB, 0x9011, 2, 5, "V", "Tension 12 V vue par le BMS",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { ObdBytes.u16(it) / 1024.0 },
        confirmed(
            ObdEcu.DB, 0x9018, 2, 5, "kW", "Puissance de charge maximale admise par la batterie",
            charge, "identified/5/measured", "bms-db",
        ) { ObdBytes.u16(it) * 0.01 },
        confirmed(
            ObdEcu.DB, 0x91C8, 3, 5, "kWh", "Énergie disponible",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { ObdBytes.u24(it) * 0.001 },
        confirmed(
            ObdEcu.DB, 0x91CD, 2, 5, "°C", "Température du liquide de la batterie",
            driveSlowCharge, "identified/5/measured", "bms-db",
        ) { (ObdBytes.u16(it) - 640) * 0.0625 },
        confirmed(
            ObdEcu.DB, 0x925F, 4, 5, "km", "Odomètre du véhicule recopié par le BMS",
            allProduction, "identified/5/measured", "bms-db",
        ) { ObdBytes.u32(it) / 100.0 },
        probable(
            ObdEcu.DB, 0x91CF, 4, 4, "km", "Kilométrage mémorisé par la batterie",
            diagOnly, "probable/4/source", "bms-db",
            guard = "Probable et réécrit par paliers : ne jamais utiliser comme odomètre",
        ) { (ObdBytes.u32(it) - 0x80000000L) / 32.0 },
        probable(
            ObdEcu.DB, 0x9003, 2, 4, "%", "État de santé du pack (source seule)",
            diagOnly, "identified/4/source", "bms-db",
            guard = "Source seule, non mesuré : pas de SoH exposé en production",
        ) { ObdBytes.u16(it) * 0.01 },

        // --- Chargeur et DC/DC DD ---
        confirmed(
            ObdEcu.DD, 0x3004, 2, 5, "V", "Tension de sortie du convertisseur 14 V",
            driveSlowCharge, "identified/5/measured", "chargeur-dd",
        ) { ObdBytes.u16(it) / 1000.0 },
        confirmed(
            ObdEcu.DD, 0x3013, 2, 5, "W", "Puissance traversant le convertisseur 14 V",
            driveSlowCharge, "identified/5/measured", "chargeur-dd",
        ) { ObdBytes.u16(it).toDouble() },
        confirmed(
            ObdEcu.DD, 0x3022, 2, 5, "°C", "Température électronique de puissance du chargeur",
            driveSlowCharge, "identified/5/measured", "chargeur-dd",
            guard = "Décalage -52 °C : l'ancien décalage -40 °C donnait +12 °C",
        ) { ObdBytes.u16(it) / 10.0 - 52.0 },
        confirmed(
            ObdEcu.DD, 0x5000, 2, 5, "V", "Tension secteur AC",
            charge, "identified/5/measured", "chargeur-dd",
        ) { ObdBytes.u16(it) / 10.0 },

        // --- Freinage 2D ---
        confirmed(
            ObdEcu.TWO_D, 0x4B04, 2, 5, "km/h", "Vitesse du véhicule vue par le frein",
            driveSlow, "identified/5/measured", "systeme-de-freinage-2d",
            guard = "Calculateur de frein répond mal pendant les charges : hors profil CHARGE",
        ) { ObdBytes.u16(it) * 0.01 },
    )

    private val byKey: Map<ObdDid, ObdPid> = pids.associateBy { it.key }

    fun find(ecu: ObdEcu, did: Int): ObdPid? = byKey[ObdDid(ecu, did)]

    fun decode(ecu: ObdEcu, did: Int, payload: List<Int>): ObdDecodeResult {
        if (ObdPrivacyPolicy.isBlocked(did)) {
            return ObdDecodeResult.Rejected(
                ecu, did, ObdRejectReason.EXCLUDED_DID,
                "DID bloqué par la politique de confidentialité",
            )
        }
        val pid = find(ecu, did)
            ?: return ObdDecodeResult.Rejected(ecu, did, ObdRejectReason.UNKNOWN_DID)
        if (payload.size < pid.expectedLengthBytes) {
            return ObdDecodeResult.Rejected(
                ecu, did, ObdRejectReason.TRUNCATED,
                "attendu ${pid.expectedLengthBytes} octets, reçu ${payload.size}",
            )
        }
        val value = runCatching { pid.decoder(payload) }.getOrElse { error ->
            return ObdDecodeResult.Rejected(
                ecu, did, ObdRejectReason.INVALID_VALUE,
                error.message,
            )
        }
        if (!value.isFinite()) {
            return ObdDecodeResult.Rejected(
                ecu, did, ObdRejectReason.INVALID_VALUE,
                "valeur non finie",
            )
        }
        return ObdDecodeResult.Decoded(pid, value)
    }
}

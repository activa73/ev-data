package com.activa73.evdata.domain.model

/** Décodage des codes constructeur présents dans le champ VCD Renault. */
data class RenaultVcdInfo(
    val raw: String,
    val tokens: List<String>,
    val batteryToken: String? = null,
    val batteryCapacityKwh: Double? = null,
    val energyToken: String? = null,
    val reducerToken: String? = null,
    val steeringToken: String? = null,
    val drivetrainToken: String? = null,
    val modelYearToken: String? = null,
)

object RenaultVcd {
    private val BATTERY_CAPACITY_KWH = mapOf(
        "40K0B" to 40.0,
        "52K0B" to 52.0,
    )
    private val ENERGY_TOKENS = setOf("ELEC", "ELECX", "PHEV")
    private val STEERING_TOKENS = setOf("LHDG", "RHDG")
    private val DRIVETRAIN_TOKENS = setOf("2WDRV", "4WDRV")
    private val MODEL_YEAR_REGEX = Regex("^MY\\d{2}[A-Z]?$")

    fun parse(raw: String?): RenaultVcdInfo? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val tokens = cleaned.split('/')
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
        val batteryToken = tokens.firstOrNull { it in BATTERY_CAPACITY_KWH }
        return RenaultVcdInfo(
            raw = cleaned,
            tokens = tokens,
            batteryToken = batteryToken,
            batteryCapacityKwh = batteryToken?.let { BATTERY_CAPACITY_KWH[it] },
            energyToken = tokens.firstOrNull { it in ENERGY_TOKENS },
            reducerToken = tokens.firstOrNull { it.endsWith("EVGB") },
            steeringToken = tokens.firstOrNull { it in STEERING_TOKENS },
            drivetrainToken = tokens.firstOrNull { it in DRIVETRAIN_TOKENS },
            modelYearToken = tokens.firstOrNull { MODEL_YEAR_REGEX.matches(it) },
        )
    }

    fun batteryCapacityKwh(raw: String?): Double? = parse(raw)?.batteryCapacityKwh
}

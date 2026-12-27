package com.activa73.evdata.data.telemetry.kamereon

import com.activa73.evdata.domain.model.RenaultCredentials
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class KamereonDiagnosticIssueOrigin(val label: String) {
    RENAULT_UNAVAILABLE("Indisponible côté Renault"),
    NETWORK_OR_APP("Échec réseau/app"),
}

data class KamereonDiagnosticIssue(
    val endpoint: String,
    val status: Int?,
    val origin: KamereonDiagnosticIssueOrigin,
    val type: String?,
    val message: String?,
) {
    val httpLabel: String
        get() = status?.let { "HTTP $it" } ?: "Aucune réponse"
}

data class KamereonDiagnosticSummary(
    val okCount: Int,
    val totalCount: Int,
    val issues: List<KamereonDiagnosticIssue>,
)

internal data class KamereonDiagEndpoint(
    val name: String,
    val url: String,
    val params: Map<String, String> = emptyMap(),
)

internal fun buildKamereonDiagnosticEndpoints(
    credentials: RenaultCredentials,
    account: String,
    vehicleVin: String,
): List<KamereonDiagEndpoint> {
    val commerce = "${credentials.kamereonUrl}/commerce/v1/accounts/$account"
    val kca = "$commerce/kamereon/kca/car-adapter"
    val kcm = "$commerce/kamereon/kcm"
    return listOf(
        KamereonDiagEndpoint("vehicles", "$commerce/vehicles"),
        KamereonDiagEndpoint("details", "$commerce/vehicles/$vehicleVin/details"),
        KamereonDiagEndpoint(
            "contracts",
            "$commerce/vehicles/$vehicleVin/contracts",
            mapOf(
                "locale" to "fr_FR",
                "brand" to "RENAULT",
                "connectedServicesContracts" to "true",
                "warranty" to "true",
                "warrantyMaintenanceContracts" to "true",
            ),
        ),
        KamereonDiagEndpoint("alerts", "$commerce/kamereon/vehicles/$vehicleVin/alerts"),
        KamereonDiagEndpoint("battery-status-v2", "$kca/v2/cars/$vehicleVin/battery-status"),
        KamereonDiagEndpoint("cockpit-v2", "$kca/v2/cars/$vehicleVin/cockpit"),
        KamereonDiagEndpoint("cockpit-v1", "$kca/v1/cars/$vehicleVin/cockpit"),
        KamereonDiagEndpoint("location", "$kca/v1/cars/$vehicleVin/location"),
        KamereonDiagEndpoint("hvac-status", "$kca/v1/cars/$vehicleVin/hvac-status"),
        KamereonDiagEndpoint("lock-status", "$kca/v1/cars/$vehicleVin/lock-status"),
        KamereonDiagEndpoint("pressure", "$kca/v1/cars/$vehicleVin/pressure"),
        KamereonDiagEndpoint("res-state", "$kca/v1/cars/$vehicleVin/res-state"),
        KamereonDiagEndpoint("charge-mode", "$kca/v1/cars/$vehicleVin/charge-mode"),
        KamereonDiagEndpoint("charge-schedule", "$kca/v1/cars/$vehicleVin/charge-schedule"),
        KamereonDiagEndpoint("charging-settings", "$kca/v1/cars/$vehicleVin/charging-settings"),
        KamereonDiagEndpoint("charge-history", "$kca/v1/cars/$vehicleVin/charge-history"),
        KamereonDiagEndpoint("charges", "$kca/v1/cars/$vehicleVin/charges"),
        KamereonDiagEndpoint("hvac-settings", "$kca/v1/cars/$vehicleVin/hvac-settings"),
        KamereonDiagEndpoint("hvac-history", "$kca/v1/cars/$vehicleVin/hvac-history"),
        KamereonDiagEndpoint("hvac-sessions", "$kca/v1/cars/$vehicleVin/hvac-sessions"),
        KamereonDiagEndpoint("notification-settings", "$kca/v1/cars/$vehicleVin/notification-settings"),
        KamereonDiagEndpoint("kcm-ev-settings", "$kcm/v1/vehicles/$vehicleVin/ev/settings"),
        KamereonDiagEndpoint("kcm-ev-soc-levels", "$kcm/v1/vehicles/$vehicleVin/ev/soc-levels"),
        KamereonDiagEndpoint("kcm-ev-soc-level", "$kcm/v1/vehicles/$vehicleVin/ev/soc-level"),
    )
}

internal fun maskVehicleVin(vehicleVin: String): String =
    if (vehicleVin.length > 6) {
        "${vehicleVin.take(4)}…${vehicleVin.takeLast(4)}"
    } else {
        vehicleVin
    }

internal fun buildKamereonDiagnosticSummary(
    entries: List<KamereonEndpointDiagnostic>,
): KamereonDiagnosticSummary {
    val issues = entries.mapNotNull { entry ->
        val status = entry.status
        if (status in 200..299) return@mapNotNull null
        if (status == null) {
            val (type, message) = splitNetworkError(entry.error)
            KamereonDiagnosticIssue(
                endpoint = entry.name,
                status = null,
                origin = KamereonDiagnosticIssueOrigin.NETWORK_OR_APP,
                type = type,
                message = message,
            )
        } else {
            val parsed = parseKamereonErrorBody(entry.body)
            KamereonDiagnosticIssue(
                endpoint = entry.name,
                status = status,
                origin = KamereonDiagnosticIssueOrigin.RENAULT_UNAVAILABLE,
                type = parsed?.type,
                message = parsed?.message ?: "Erreur HTTP $status",
            )
        }
    }
    return KamereonDiagnosticSummary(
        okCount = entries.count { it.status in 200..299 },
        totalCount = entries.size,
        issues = issues,
    )
}

private data class ParsedKamereonError(
    val type: String?,
    val message: String?,
)

private val diagnosticJson = Json { ignoreUnknownKeys = true; isLenient = true }

private fun parseKamereonErrorBody(body: String?): ParsedKamereonError? {
    val raw = body?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val root = runCatching {
        diagnosticJson.parseToJsonElement(raw) as? JsonObject
    }.getOrNull() ?: return ParsedKamereonError(
        type = null,
        message = raw.take(240),
    )
    val type = root.stringValue("type")
    val message = root.arrayObjects("messages")
        .firstNotNullOfOrNull { obj ->
            obj.stringValue("message") ?: obj.stringValue("errorMessage") ?: obj.stringValue("code")
        }
        ?: root.arrayObjects("errors")
            .firstNotNullOfOrNull { obj ->
                obj.stringValue("errorMessage") ?: obj.stringValue("message") ?: obj.stringValue("errorCode")
            }
    return ParsedKamereonError(
        type = type,
        message = message?.let { flattenNestedJsonMessage(it) },
    )
}

private fun flattenNestedJsonMessage(raw: String, depth: Int = 0): String {
    val trimmed = raw.trim()
    if (depth >= 2 || !trimmed.startsWith("{")) return trimmed
    val nested = runCatching {
        diagnosticJson.parseToJsonElement(trimmed) as? JsonObject
    }.getOrNull() ?: return trimmed
    val message = nested.arrayObjects("messages")
        .firstNotNullOfOrNull { obj -> obj.stringValue("message") ?: obj.stringValue("errorMessage") }
        ?: nested.arrayObjects("errors")
            .firstNotNullOfOrNull { obj -> obj.stringValue("errorMessage") ?: obj.stringValue("message") }
        ?: return trimmed
    return flattenNestedJsonMessage(message, depth + 1)
}

private fun splitNetworkError(error: String?): Pair<String?, String?> {
    val raw = error?.trim().orEmpty()
    if (raw.isEmpty()) return null to "Erreur réseau ou applicative inconnue"
    val separator = raw.indexOf(':')
    if (separator > 0) {
        val type = raw.substring(0, separator).trim()
            .takeIf { it.isNotBlank() && !it.contains(' ') }
        val message = raw.substring(separator + 1).trim().takeIf { it.isNotBlank() }
        if (type != null) return type to (message ?: raw)
    }
    return null to raw
}

private fun JsonObject.stringValue(key: String): String? =
    (this[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() && it != "null" }

private fun JsonObject.arrayObjects(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

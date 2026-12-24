package com.activa73.evdata.data.telemetry.kamereon

import com.activa73.evdata.domain.model.RenaultCredentials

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

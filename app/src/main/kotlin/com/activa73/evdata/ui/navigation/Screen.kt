package com.activa73.evdata.ui.navigation

sealed class Screen(val route: String) {
    data object Dashboard : Screen("dashboard")
    data object Trips : Screen("trips")
    data object TripDetail : Screen("trip_detail/{tripId}?merged={merged}") {
        fun createRoute(tripId: String, merged: Boolean = false) =
            "trip_detail/$tripId?merged=$merged"
    }
    data object Charges : Screen("charges")
    data object ChargeDetail : Screen("charge_detail/{chargeId}") {
        fun createRoute(chargeId: String) = "charge_detail/$chargeId"
    }
    data object Stats : Screen("stats")
    data object VehicleDetails : Screen("vehicle_details")
    data object Settings : Screen("settings")
    data object SettingsAdvanced : Screen("settings_advanced")
    data object ObdCapture : Screen("obd_capture")
    data object Notice : Screen("notice")

    companion object {
        val mainTabRoutes: Set<String>
            get() = setOf(
                Dashboard.route,
                Trips.route,
                Charges.route,
                Stats.route,
            )
    }
}

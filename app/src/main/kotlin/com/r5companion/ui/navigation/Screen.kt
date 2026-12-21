package com.r5companion.ui.navigation

sealed class Screen(val route: String) {
    data object Dashboard : Screen("dashboard")
    data object Trips : Screen("trips")
    data object Charges : Screen("charges")
    data object Stats : Screen("stats")
}

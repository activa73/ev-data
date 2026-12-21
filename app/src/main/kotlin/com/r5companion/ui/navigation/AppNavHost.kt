package com.r5companion.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.r5companion.ui.dashboard.DashboardScreen
import com.r5companion.ui.trips.TripsScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Dashboard.route,
    ) {
        composable(Screen.Dashboard.route) {
            DashboardScreen(onOpenTrips = { navController.navigate(Screen.Trips.route) })
        }
        composable(Screen.Trips.route) {
            TripsScreen(onBack = { navController.popBackStack() })
        }
    }
}

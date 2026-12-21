package com.r5companion.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.r5companion.ui.charges.ChargesScreen
import com.r5companion.ui.dashboard.DashboardScreen
import com.r5companion.ui.stats.StatsScreen
import com.r5companion.ui.trips.TripsScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Dashboard.route,
    ) {
        composable(Screen.Dashboard.route) {
            DashboardScreen(
                onOpenTrips = { navController.navigate(Screen.Trips.route) },
                onOpenCharges = { navController.navigate(Screen.Charges.route) },
                onOpenStats = { navController.navigate(Screen.Stats.route) },
            )
        }
        composable(Screen.Trips.route) {
            TripsScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Charges.route) {
            ChargesScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Stats.route) {
            StatsScreen(onBack = { navController.popBackStack() })
        }
    }
}

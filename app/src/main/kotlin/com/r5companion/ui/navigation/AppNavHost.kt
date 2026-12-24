package com.r5companion.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.r5companion.ui.charges.ChargesScreen
import com.r5companion.ui.dashboard.DashboardScreen
import com.r5companion.ui.notice.NoticeScreen
import com.r5companion.ui.settings.SettingsAdvancedScreen
import com.r5companion.ui.settings.SettingsScreen
import com.r5companion.ui.stats.StatsScreen
import com.r5companion.ui.trips.TripDetailScreen
import com.r5companion.ui.trips.TripsScreen
import com.r5companion.ui.vehicle.VehicleDetailsScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Dashboard.route,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable(Screen.Dashboard.route) {
            DashboardScreen(
                onOpenTrips = { navController.navigate(Screen.Trips.route) },
                onOpenTrip = { tripId -> navController.navigate(Screen.TripDetail.createRoute(tripId)) },
                onOpenCharges = { navController.navigate(Screen.Charges.route) },
                onOpenStats = { navController.navigate(Screen.Stats.route) },
                onOpenVehicleDetails = { navController.navigate(Screen.VehicleDetails.route) },
                onOpenSettings = { navController.navigate(Screen.Settings.route) },
                onOpenNotice = { navController.navigate(Screen.Notice.route) },
            )
        }
        composable(Screen.Trips.route) {
            TripsScreen(
                onBack = { navController.popBackStack() },
                onTripClick = { tripId -> navController.navigate(Screen.TripDetail.createRoute(tripId)) },
            )
        }
        composable(
            route = Screen.TripDetail.route,
            arguments = listOf(navArgument("tripId") { type = NavType.StringType }),
        ) {
            TripDetailScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Charges.route) {
            ChargesScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Stats.route) {
            StatsScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.VehicleDetails.route) {
            VehicleDetailsScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAdvanced = { navController.navigate(Screen.SettingsAdvanced.route) },
            )
        }
        composable(Screen.SettingsAdvanced.route) {
            SettingsAdvancedScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Notice.route) {
            NoticeScreen(onBack = { navController.popBackStack() })
        }
    }
}

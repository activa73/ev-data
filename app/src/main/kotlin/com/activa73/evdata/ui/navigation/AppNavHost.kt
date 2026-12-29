package com.activa73.evdata.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.activa73.evdata.R
import com.activa73.evdata.ui.charges.ChargeDetailScreen
import com.activa73.evdata.ui.charges.ChargesScreen
import com.activa73.evdata.ui.dashboard.DashboardScreen
import com.activa73.evdata.ui.notice.NoticeScreen
import com.activa73.evdata.ui.obdcapture.ObdCaptureScreen
import com.activa73.evdata.ui.settings.SettingsAdvancedScreen
import com.activa73.evdata.ui.settings.SettingsScreen
import com.activa73.evdata.ui.stats.StatsScreen
import com.activa73.evdata.ui.trips.TripDetailScreen
import com.activa73.evdata.ui.trips.TripsScreen
import com.activa73.evdata.ui.vehicle.VehicleDetailsScreen

private data class BottomNavTab(
    val screen: Screen,
    val label: String,
)

private val bottomNavTabs = listOf(
    BottomNavTab(Screen.Dashboard, "Accueil"),
    BottomNavTab(Screen.Trips, "Trajets"),
    BottomNavTab(Screen.Charges, "Recharges"),
    BottomNavTab(Screen.Stats, "Stats"),
)

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in Screen.mainTabRoutes

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavTabs.forEach { tab ->
                        val selected = currentRoute == tab.screen.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(tab.screen.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { BottomNavIcon(tab.screen) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    onOpenTrip = { tripId -> navController.navigate(Screen.TripDetail.createRoute(tripId)) },
                    onOpenCharge = { chargeId ->
                        navController.navigate(Screen.ChargeDetail.createRoute(chargeId))
                    },
                    onOpenVehicleDetails = { navController.navigate(Screen.VehicleDetails.route) },
                    onOpenSettings = { navController.navigate(Screen.Settings.route) },
                    onOpenNotice = { navController.navigate(Screen.Notice.route) },
                    onOpenAutoDetectionSettings = {
                        navController.navigate(Screen.SettingsAdvanced.route)
                    },
                )
            }
            composable(Screen.Trips.route) {
                TripsScreen(
                    onTripClick = { tripId -> navController.navigate(Screen.TripDetail.createRoute(tripId)) },
                    onMergedTripOpen = { tripId ->
                        navController.navigate(Screen.TripDetail.createRoute(tripId, merged = true))
                    },
                )
            }
            composable(
                route = Screen.TripDetail.route,
                arguments = listOf(
                    navArgument("tripId") { type = NavType.StringType },
                    navArgument("merged") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                TripDetailScreen(
                    onBack = { navController.popBackStack() },
                    showMergeConfirmation = entry.arguments?.getBoolean("merged") ?: false,
                )
            }
            composable(Screen.Charges.route) {
                ChargesScreen(
                    onChargeClick = { chargeId ->
                        navController.navigate(Screen.ChargeDetail.createRoute(chargeId))
                    },
                )
            }
            composable(
                route = Screen.ChargeDetail.route,
                arguments = listOf(navArgument("chargeId") { type = NavType.StringType }),
            ) {
                ChargeDetailScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Stats.route) {
                StatsScreen()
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
                SettingsAdvancedScreen(
                    onBack = { navController.popBackStack() },
                    onOpenObdCapture = { navController.navigate(Screen.ObdCapture.route) },
                )
            }
            composable(Screen.ObdCapture.route) {
                ObdCaptureScreen(onClose = { navController.popBackStack() })
            }
            composable(Screen.Notice.route) {
                NoticeScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

@Composable
private fun BottomNavIcon(screen: Screen) {
    when (screen) {
        Screen.Dashboard -> Icon(
            imageVector = Icons.Filled.Home,
            contentDescription = null,
        )
        Screen.Trips -> Icon(
            painter = painterResource(R.drawable.ic_nav_trips),
            contentDescription = null,
        )
        Screen.Charges -> Icon(
            painter = painterResource(R.drawable.ic_nav_charges),
            contentDescription = null,
        )
        Screen.Stats -> Icon(
            painter = painterResource(R.drawable.ic_nav_stats),
            contentDescription = null,
        )
        else -> Unit
    }
}

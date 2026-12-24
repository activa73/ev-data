package com.r5companion.ui

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.r5companion.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
    )

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun dashboardShowsMainActionsAndSyncStatus() {
        composeRule.onNodeWithText("R5 Connect").assertIsDisplayed()
        composeRule.onAllNodes(hasText("Synchron", substring = true))
            .onFirst()
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Actualiser").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Réglages").assertIsDisplayed()
        composeRule.onNodeWithText("Démarrer le trajet").performScrollTo().assertIsDisplayed()
        listOf("Accueil", "Trajets", "Recharges", "Stats").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
    }

    @Test
    fun navigatesToTripJournalWithBottomBar() {
        composeRule.onNodeWithText("Trajets").performClick()
        composeRule.onNodeWithText("Journal des trajets").assertIsDisplayed()
        composeRule.onNodeWithText("Semaine").assertIsDisplayed()
        composeRule.onNodeWithText("Accueil").performClick()
        composeRule.onNodeWithText("R5 Connect").assertIsDisplayed()
    }

    @Test
    fun navigatesToChargeJournalWithBottomBar() {
        composeRule.onNodeWithText("Recharges").performClick()
        composeRule.onNodeWithText("Journal des recharges").assertIsDisplayed()
        composeRule.onNodeWithText("Semaine").assertIsDisplayed()
        composeRule.onNodeWithText("Accueil").performClick()
        composeRule.onNodeWithText("R5 Connect").assertIsDisplayed()
    }

    @Test
    fun navigatesToStatsAndShowsComparison() {
        composeRule.onNodeWithText("Stats").performClick()
        composeRule.onNodeWithText("Statistiques & bilans").assertIsDisplayed()
        composeRule.onNodeWithText("Comparaison").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Accueil").performClick()
        composeRule.onNodeWithText("R5 Connect").assertIsDisplayed()
    }

    @Test
    fun navigatesToSettingsShowsTariffsThermalAndAdvanced() {
        composeRule.onNodeWithContentDescription("Réglages").performClick()
        composeRule.onNodeWithText("Compte My Renault").assertIsDisplayed()
        composeRule.onNodeWithText("Tarifs électricité").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Comparaison thermique").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Conso (L/100 km)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Essence (€/L)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Avancé").performScrollTo().performClick()
        composeRule.onNodeWithText("Réglages avancés").assertIsDisplayed()
    }

    @Test
    fun navigatesToNoticeFromSettingsShowsRenaultDisclaimer() {
        composeRule.onNodeWithContentDescription("Réglages").performClick()
        composeRule.onNodeWithText("Notice").performScrollTo().performClick()
        composeRule.onNodeWithText("Notice d’utilisation").assertIsDisplayed()
        composeRule.onNodeWithText("Avertissement — application indépendante")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("non affiliée à Renault", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}

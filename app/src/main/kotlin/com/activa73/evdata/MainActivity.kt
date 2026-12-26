package com.activa73.evdata

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.activa73.evdata.data.trip.TripStateReconciler
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TripAutoDetectionController
import com.activa73.evdata.ui.navigation.AppNavHost
import com.activa73.evdata.ui.theme.EvDataTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var tripAutoDetectionController: TripAutoDetectionController

    @Inject
    lateinit var tripStateReconciler: TripStateReconciler

    override fun onResume() {
        super.onResume()
        SyncScheduling.requestOnForeground(this)
        // Répare un état orphelin puis rattrape une détection manquée en arrière-plan.
        lifecycleScope.launch {
            runCatching { tripStateReconciler.reconcile() }
            runCatching { tripAutoDetectionController.evaluateCurrent() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
            EvDataTheme(
                interfaceColor = settings?.interfaceColor ?: InterfaceColor.DEFAULT,
            ) {
                AppNavHost()
            }
        }
    }
}

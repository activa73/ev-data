package com.activa73.evdata

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.ui.navigation.AppNavHost
import com.activa73.evdata.ui.theme.EvDataTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onResume() {
        super.onResume()
        SyncScheduling.requestOnForeground(this)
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

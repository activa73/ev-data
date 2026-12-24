package com.r5companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.data.worker.SyncScheduling
import com.r5companion.domain.model.InterfaceColor
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.ui.navigation.AppNavHost
import com.r5companion.ui.theme.R5CompanionTheme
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
            R5CompanionTheme(
                interfaceColor = settings?.interfaceColor ?: InterfaceColor.DEFAULT,
            ) {
                AppNavHost()
            }
        }
    }
}

package com.r5companion.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.usecase.DetectVehicleProfileUseCase
import com.r5companion.service.TripRecordingService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Démarre/arrête l'enregistrement sur connexion/déconnexion Bluetooth du véhicule. */
@AndroidEntryPoint
class BluetoothConnectionReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var detectVehicleProfileUseCase: DetectVehicleProfileUseCase

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED &&
            action != BluetoothDevice.ACTION_ACL_DISCONNECTED
        ) {
            return
        }

        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
        }
        val mac = try {
            device?.address
        } catch (securityException: SecurityException) {
            null
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val configuredMac = settingsRepository.settings.first().bluetoothMacAddress
                if (configuredMac.isNullOrBlank() || mac == null ||
                    !configuredMac.equals(mac, ignoreCase = true)
                ) {
                    return@launch
                }

                if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                    runCatching { detectVehicleProfileUseCase.detectAndApply() }
                }

                val serviceIntent = Intent(context, TripRecordingService::class.java).apply {
                    this.action = if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                        TripRecordingService.ACTION_START
                    } else {
                        TripRecordingService.ACTION_STOP
                    }
                }
                runCatching { context.startForegroundService(serviceIntent) }
                    .onFailure { runCatching { context.startService(serviceIntent) } }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

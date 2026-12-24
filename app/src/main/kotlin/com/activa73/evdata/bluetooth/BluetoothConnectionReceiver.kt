package com.activa73.evdata.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.activa73.evdata.data.bluetooth.isLikelyVehicleName
import com.activa73.evdata.data.worker.TripStartMonitorScheduling
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TripAutoDetectionController
import com.activa73.evdata.domain.usecase.DetectVehicleProfileUseCase
import com.activa73.evdata.domain.usecase.TripDetectionDecision
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** À la connexion du véhicule, lance la détection profil + l'évaluation automatique du trajet. */
@AndroidEntryPoint
class BluetoothConnectionReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var detectVehicleProfileUseCase: DetectVehicleProfileUseCase
    @Inject lateinit var tripAutoDetectionController: TripAutoDetectionController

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
        val deviceName = try {
            device?.name
        } catch (securityException: SecurityException) {
            null
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val configuredMac = settingsRepository.settings.first().bluetoothMacAddress
                val matchesConfigured = !configuredMac.isNullOrBlank() && mac != null &&
                    configuredMac.equals(mac, ignoreCase = true)
                val autoDetected = configuredMac.isNullOrBlank() && mac != null &&
                    deviceName != null && isLikelyVehicleName(deviceName)
                if (autoDetected && action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                    settingsRepository.setBluetoothMacAddress(mac)
                }
                if (!matchesConfigured && !autoDetected) {
                    return@launch
                }

                if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                    runCatching { detectVehicleProfileUseCase.detectAndApply() }
                } else {
                    runCatching { TripStartMonitorScheduling.stop(context) }
                }
                val decision = runCatching { tripAutoDetectionController.evaluateCurrent() }
                    .getOrDefault(TripDetectionDecision.NONE)
                if (action == BluetoothDevice.ACTION_ACL_CONNECTED &&
                    decision != TripDetectionDecision.START
                ) {
                    runCatching { TripStartMonitorScheduling.start(context) }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

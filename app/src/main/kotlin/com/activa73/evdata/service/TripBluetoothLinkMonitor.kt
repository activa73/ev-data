package com.activa73.evdata.service

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.activa73.evdata.data.bluetooth.VehicleBluetoothConnection

/** Écoute la connexion/déconnexion du Bluetooth véhicule pendant l'enregistrement. */
internal class TripBluetoothLinkMonitor(
    private val context: Context,
    private val onDisconnected: () -> Unit,
    private val onReconnected: () -> Unit,
) {
    @Volatile
    var vehicleMac: String? = null

    /** MAC du dongle OBD (SPP) : ses événements ACL ne doivent pas toucher le suivi véhicule. */
    @Volatile
    var obdDeviceMac: String? = null

    @Volatile
    var isConnected: Boolean = false
        private set

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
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
            val mac = runCatching { device?.address }.getOrNull()
            if (!isVehicleBluetoothEvent(vehicleMac, obdDeviceMac, mac)) return
            when (action) {
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    isConnected = false
                    onDisconnected()
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    isConnected = true
                    onReconnected()
                }
            }
        }
    }

    fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }.isSuccess
        refreshConnectionState()
    }

    fun unregister() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
        isConnected = false
    }

    private fun refreshConnectionState() {
        isConnected = VehicleBluetoothConnection.isConnected(context, vehicleMac)
    }
}

/**
 * Filtre pur des événements ACL : seuls ceux du MAC véhicule comptent.
 * Un événement du dongle OBD (socket SPP) est ignoré sans bloquer le suivi.
 */
internal fun isVehicleBluetoothEvent(
    vehicleMac: String?,
    obdDeviceMac: String?,
    eventMac: String?,
): Boolean {
    val vehicle = vehicleMac?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    val event = eventMac?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    val obd = obdDeviceMac?.trim()?.takeIf { it.isNotEmpty() }
    if (obd != null && event.equals(obd, ignoreCase = true) &&
        !event.equals(vehicle, ignoreCase = true)
    ) {
        return false
    }
    return event.equals(vehicle, ignoreCase = true)
}

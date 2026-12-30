package com.activa73.evdata.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Vérifie que le Bluetooth du véhicule configuré est actuellement connecté. */
object VehicleBluetoothConnection {
    private val PROFILES = listOf(
        BluetoothProfile.GATT,
        BluetoothProfile.GATT_SERVER,
        BluetoothProfile.A2DP,
        BluetoothProfile.HEADSET,
    )

    @SuppressLint("MissingPermission")
    fun isConnected(context: Context, vehicleMac: String?): Boolean {
        val configured = vehicleMac?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (!hasBluetoothConnectPermission(context)) return false
        return runCatching {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                ?: return@runCatching false
            PROFILES.any { profile ->
                runCatching {
                    isVehicleMacConnected(
                        configuredMac = configured,
                        connectedMacs = manager.getConnectedDevices(profile)
                            .map { device -> device.address },
                    )
                }.getOrDefault(false)
            }
        }.getOrDefault(false)
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
                PackageManager.PERMISSION_GRANTED
        }
}

/** Filtre pur : le MAC configuré doit correspondre exactement à un appareil connecté. */
internal fun isVehicleMacConnected(
    configuredMac: String?,
    connectedMacs: List<String?>,
): Boolean {
    val configured = configuredMac?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    return connectedMacs.any { mac ->
        mac?.trim()?.equals(configured, ignoreCase = true) == true
    }
}

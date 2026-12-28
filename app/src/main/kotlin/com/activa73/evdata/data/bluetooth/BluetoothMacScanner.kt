package com.activa73.evdata.data.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

data class BluetoothScanResult(
    val candidates: List<BluetoothDeviceCandidate>,
    val bluetoothEnabled: Boolean,
    val permissionMissing: Boolean = false,
)

data class LikelyBluetoothMacs(
    val vehicle: BluetoothDeviceCandidate? = null,
    val obd: BluetoothDeviceCandidate? = null,
)

/** Appareils déjà appairés + découverte Bluetooth classique (timeout 15 s). */
@Singleton
class BluetoothMacScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val adapter: BluetoothAdapter?
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun hasBluetoothPermissions(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun scan(timeoutMs: Long = 15_000L): BluetoothScanResult = withContext(Dispatchers.IO) {
        val bluetoothAdapter = adapter
            ?: return@withContext BluetoothScanResult(emptyList(), bluetoothEnabled = false)
        if (!hasBluetoothPermissions()) {
            return@withContext BluetoothScanResult(
                emptyList(),
                bluetoothEnabled = bluetoothAdapter.isEnabled,
                permissionMissing = true,
            )
        }
        if (!bluetoothAdapter.isEnabled) {
            return@withContext BluetoothScanResult(emptyList(), bluetoothEnabled = false)
        }

        val results = LinkedHashMap<String, BluetoothDeviceCandidate>()

        // 1. Appareils déjà appairés (le véhicule y figure souvent).
        runCatching {
            bluetoothAdapter.bondedDevices.orEmpty().forEach { device ->
                addCandidate(results, device)
            }
        }

        // 2. Découverte des appareils à proximité.
        val discoveryFinished = CompletableDeferred<Unit>()
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND).apply {
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(
                                BluetoothDevice.EXTRA_DEVICE,
                                BluetoothDevice::class.java,
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        }
                        device?.let { addCandidate(results, it) }
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        discoveryFinished.complete(Unit)
                    }
                }
            }
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            null,
            Handler(Looper.getMainLooper()),
            ContextCompat.RECEIVER_EXPORTED,
        )
        try {
            runCatching { bluetoothAdapter.startDiscovery() }
            withTimeoutOrNull(timeoutMs) { discoveryFinished.await() }
            runCatching { bluetoothAdapter.cancelDiscovery() }
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }

        val sorted = results.values.sortedWith(
            compareBy(
                { if (isLikelyVehicleName(it.name)) 0 else 1 },
                { it.name.lowercase() },
            ),
        )
        BluetoothScanResult(sorted, bluetoothEnabled = true)
    }

    /**
     * Détecte automatiquement la MAC d'un véhicule probable et/ou d'un dongle OBD :
     * d'abord parmi les appareils déjà appairés (rapide, sans découverte), puis par
     * découverte Bluetooth si l'un des deux manque.
     */
    suspend fun findLikelyBluetoothMacs(timeoutMs: Long = 10_000L): LikelyBluetoothMacs =
        withContext(Dispatchers.IO) {
            if (!hasBluetoothPermissions()) return@withContext LikelyBluetoothMacs()
            val bluetoothAdapter = adapter ?: return@withContext LikelyBluetoothMacs()
            if (!bluetoothAdapter.isEnabled) return@withContext LikelyBluetoothMacs()

            val bonded = runCatching {
                bluetoothAdapter.bondedDevices.orEmpty().mapNotNull { toCandidate(it) }
            }.getOrDefault(emptyList())
            var vehicle = bonded.firstOrNull { isLikelyVehicleName(it.name) }
            var obd = bonded.firstOrNull { isLikelyObdAdapterName(it.name) }
            if (vehicle == null || obd == null) {
                val scanned = scan(timeoutMs).candidates
                vehicle = vehicle ?: scanned.firstOrNull { isLikelyVehicleName(it.name) }
                obd = obd ?: scanned.firstOrNull { isLikelyObdAdapterName(it.name) }
            }
            LikelyBluetoothMacs(vehicle = vehicle, obd = obd)
        }

    suspend fun findLikelyVehicleMac(timeoutMs: Long = 10_000L): BluetoothDeviceCandidate? =
        findLikelyBluetoothMacs(timeoutMs).vehicle

    suspend fun findLikelyObdMac(timeoutMs: Long = 10_000L): BluetoothDeviceCandidate? =
        findLikelyBluetoothMacs(timeoutMs).obd

    private fun toCandidate(device: BluetoothDevice): BluetoothDeviceCandidate? {
        val address = try {
            device.address
        } catch (securityException: SecurityException) {
            null
        } ?: return null
        val name = try {
            device.name
        } catch (securityException: SecurityException) {
            null
        } ?: return null
        if (name.isBlank()) return null
        return BluetoothDeviceCandidate(name = name, address = address)
    }

    private fun addCandidate(
        results: MutableMap<String, BluetoothDeviceCandidate>,
        device: BluetoothDevice,
    ) {
        val candidate = toCandidate(device) ?: return
        results[candidate.address] = candidate
    }
}

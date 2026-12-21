package com.r5companion.data.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

/** Appareils déjà appairés + découverte Bluetooth classique (timeout 15 s). */
@Singleton
class BluetoothMacScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val adapter: BluetoothAdapter?
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    suspend fun scan(timeoutMs: Long = 15_000L): BluetoothScanResult = withContext(Dispatchers.IO) {
        val bluetoothAdapter = adapter
            ?: return@withContext BluetoothScanResult(emptyList(), bluetoothEnabled = false)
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

    private fun addCandidate(
        results: MutableMap<String, BluetoothDeviceCandidate>,
        device: BluetoothDevice,
    ) {
        val address = try {
            device.address
        } catch (securityException: SecurityException) {
            null
        } ?: return
        val name = try {
            device.name
        } catch (securityException: SecurityException) {
            null
        } ?: return
        if (name.isBlank()) return
        results[address] = BluetoothDeviceCandidate(name = name, address = address)
    }
}

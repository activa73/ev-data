package com.activa73.evdata.data.telemetry.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Transport RFCOMM/SPP vers un adaptateur ELM327 Bluetooth Classic (ex. Vgate vLinker MC).
 *
 * Le socket RFCOMM SPP est exclusif : si un autre téléphone ou une autre application
 * le détient déjà, `connect()` échoue avec [ObdTransportFailure.OCCUPIED] sans laisser
 * de socket ouvert.
 */
@SuppressLint("MissingPermission")
class BluetoothSppObdTransport(
    private val context: Context,
    private val macAddress: String,
    private val timeouts: ObdTransportTimeouts = ObdTransportTimeouts(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ObdTransport {

    @Volatile
    private var socket: BluetoothSocket? = null

    @Volatile
    private var input: InputStream? = null

    @Volatile
    private var output: OutputStream? = null

    override suspend fun connect() {
        if (socket != null) return

        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: throw ObdTransportException(
                ObdTransportFailure.BLUETOOTH_DISABLED,
                "Bluetooth indisponible sur cet appareil",
            )
        if (!hasConnectPermission()) {
            throw ObdTransportException(
                ObdTransportFailure.PERMISSION_DENIED,
                "Permission BLUETOOTH_CONNECT manquante",
            )
        }
        if (!adapter.isEnabled) {
            throw ObdTransportException(
                ObdTransportFailure.BLUETOOTH_DISABLED,
                "Bluetooth désactivé",
            )
        }
        if (!BluetoothAdapter.checkBluetoothAddress(macAddress)) {
            throw ObdTransportException(
                ObdTransportFailure.DEVICE_NOT_FOUND,
                "Adresse MAC Bluetooth invalide",
            )
        }

        val device = runCatching { adapter.getRemoteDevice(macAddress) }.getOrElse { error ->
            throw ObdTransportException(
                ObdTransportFailure.DEVICE_NOT_FOUND,
                "Adaptateur OBD introuvable ($macAddress)",
                error,
            )
        }
        runCatching { if (adapter.isDiscovering) adapter.cancelDiscovery() }

        val newSocket = connectSocket(device)

        val streams = try {
            newSocket.inputStream to newSocket.outputStream
        } catch (error: IOException) {
            closeQuietly(newSocket)
            throw ObdTransportException(
                ObdTransportFailure.IO_ERROR,
                "Flux SPP indisponible : ${error.message ?: "erreur inconnue"}",
                error,
            )
        }
        input = streams.first
        output = streams.second
        socket = newSocket
    }

    override suspend fun exchange(command: String, timeoutMs: Long): String {
        if (command.any { it == '\r' || it == '\n' }) {
            throw ObdTransportException(
                ObdTransportFailure.PROTOCOL_ERROR,
                "Commande ELM327 invalide (retour à la ligne interdit)",
            )
        }
        val currentInput = input
        val currentOutput = output
        if (currentInput == null || currentOutput == null || socket == null) {
            throw ObdTransportException(
                ObdTransportFailure.IO_ERROR,
                "Transport SPP non connecté",
            )
        }

        return try {
            withTimeout(timeoutMs) {
                runInterruptible(ioDispatcher) {
                    drainInput(currentInput)
                    currentOutput.write((command + "\r").toByteArray(Charsets.US_ASCII))
                    currentOutput.flush()
                    readUntilPrompt(currentInput)
                }
            }
        } catch (error: TimeoutCancellationException) {
            closeSocket()
            throw ObdTransportException(
                ObdTransportFailure.TIMEOUT,
                "Délai dépassé pour la commande ELM327 ($command)",
                error,
            )
        } catch (error: SecurityException) {
            closeSocket()
            throw ObdTransportException(
                ObdTransportFailure.PERMISSION_DENIED,
                "Permission Bluetooth refusée pendant l'échange SPP",
                error,
            )
        } catch (error: IOException) {
            closeSocket()
            throw ObdTransportException(
                ObdTransportFailure.IO_ERROR,
                "Erreur d'échange SPP : ${error.message ?: "erreur inconnue"}",
                error,
            )
        }
    }

    private suspend fun connectSocket(device: BluetoothDevice): BluetoothSocket {
        val secureFactory = { device.createRfcommSocketToServiceRecord(SPP_UUID) }
        val insecureFactory = { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) }
        val bonded = device.bondState == BluetoothDevice.BOND_BONDED
        val factories = if (bonded) {
            listOf(secureFactory, insecureFactory)
        } else {
            listOf(insecureFactory, secureFactory)
        }
        val errors = mutableListOf<Exception>()
        var occupied = false

        for ((index, factory) in factories.withIndex()) {
            if (index > 0) delay(SOCKET_RETRY_DELAY_MS)
            val candidate = try {
                factory()
            } catch (error: SecurityException) {
                throw ObdTransportException(
                    ObdTransportFailure.PERMISSION_DENIED,
                    "Permission Bluetooth refusée à la création du socket SPP",
                    error,
                )
            } catch (error: IOException) {
                errors += error
                continue
            }
            try {
                withTimeout(timeouts.connectTimeoutMs) {
                    runInterruptible(ioDispatcher) { candidate.connect() }
                }
                return candidate
            } catch (error: TimeoutCancellationException) {
                closeQuietly(candidate)
                errors += ObdTransportException(
                    ObdTransportFailure.CONNECT_FAILED,
                    "Délai de connexion SPP dépassé (dongle occupé ou hors portée)",
                    error,
                )
            } catch (error: SecurityException) {
                closeQuietly(candidate)
                throw ObdTransportException(
                    ObdTransportFailure.PERMISSION_DENIED,
                    "Permission Bluetooth refusée pendant la connexion SPP",
                    error,
                )
            } catch (error: IOException) {
                closeQuietly(candidate)
                if (classifySppConnectError(error) == ObdTransportFailure.OCCUPIED) {
                    occupied = true
                }
                errors += error
            } catch (error: CancellationException) {
                closeQuietly(candidate)
                throw error
            } catch (error: Exception) {
                closeQuietly(candidate)
                errors += error
            }
        }

        val failure = if (occupied) {
            ObdTransportFailure.OCCUPIED
        } else {
            ObdTransportFailure.CONNECT_FAILED
        }
        val details = errors
            .mapNotNull { it.message?.takeIf(String::isNotBlank) ?: it.javaClass.simpleName }
            .distinct()
            .joinToString(" | ")
            .ifBlank { "erreur inconnue" }
        val base = if (failure == ObdTransportFailure.OCCUPIED) {
            "Socket SPP déjà occupé par un autre appareil ou une autre application"
        } else {
            "Connexion SPP impossible"
        }
        val pairingHint = if (!bonded) {
            "Dongle non appairé : appairez-le dans les réglages Bluetooth Android (code 1234). "
        } else {
            ""
        }
        val message = "$pairingHint$base : $details"
        Log.w(TAG, "Échec connexion SPP $macAddress : $message")
        throw ObdTransportException(failure, message, errors.lastOrNull())
    }

    override suspend fun disconnect() {
        closeSocket()
    }

    private fun hasConnectPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun drainInput(stream: InputStream) {
        val buffer = ByteArray(256)
        var discarded = 0
        while (stream.available() > 0 && discarded < MAX_DRAIN_BYTES) {
            val read = stream.read(buffer, 0, minOf(buffer.size, stream.available()))
            if (read <= 0) break
            discarded += read
        }
    }

    private fun readUntilPrompt(stream: InputStream): String {
        val out = StringBuilder()
        while (true) {
            val byte = stream.read()
            if (byte < 0) throw IOException("flux SPP fermé avant le prompt ELM327")
            val char = byte.toInt().toChar()
            out.append(char)
            if (char == '>') return out.toString()
            if (out.length > MAX_RESPONSE_CHARS) {
                throw IOException("réponse ELM327 trop longue (${out.length} caractères)")
            }
        }
    }

    private fun closeSocket() {
        val current = socket
        socket = null
        input = null
        output = null
        if (current != null) closeQuietly(current)
    }

    private fun closeQuietly(target: BluetoothSocket) {
        runCatching { target.close() }
    }

    companion object {
        private const val TAG = "ObdSppTransport"
        private const val SOCKET_RETRY_DELAY_MS = 300L
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val MAX_DRAIN_BYTES = 4096
        private const val MAX_RESPONSE_CHARS = 4096
    }
}

/** Classe les erreurs RFCOMM usuelles sans faire remonter de crash à l'appelant. */
internal fun classifySppConnectError(error: IOException): ObdTransportFailure {
    val message = (error.message ?: "").lowercase()
    val occupiedMarkers = listOf(
        "busy",
        "occupied",
        "in use",
    )
    return if (occupiedMarkers.any { message.contains(it) }) {
        ObdTransportFailure.OCCUPIED
    } else {
        ObdTransportFailure.CONNECT_FAILED
    }
}

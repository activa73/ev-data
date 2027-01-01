package com.activa73.evdata.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.activa73.evdata.MainActivity

/**
 * Maintient la capture OBD active écran éteint / application en arrière-plan
 * pendant la lecture continue (socket SPP, GPS et audio).
 */
class ObdCaptureKeepAliveService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel(this)
        val microphone = intent?.getBooleanExtra(EXTRA_MICROPHONE, false) == true
        val gps = intent?.getBooleanExtra(EXTRA_GPS, false) == true
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && gps) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && microphone) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        val result = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(this, microphone, gps),
                types,
            )
        }
        if (result.isFailure) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "obd_capture"
        private const val NOTIFICATION_ID = 2003
        private const val EXTRA_MICROPHONE = "microphone"
        private const val EXTRA_GPS = "gps"

        fun start(
            context: Context,
            withMicrophone: Boolean = false,
            withGps: Boolean = false,
        ) {
            runCatching {
                val intent = Intent(context, ObdCaptureKeepAliveService::class.java)
                    .putExtra(EXTRA_MICROPHONE, withMicrophone)
                    .putExtra(EXTRA_GPS, withGps)
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, ObdCaptureKeepAliveService::class.java))
            }
        }

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Capture OBD",
                    NotificationManager.IMPORTANCE_LOW,
                )
                context.getSystemService(NotificationManager::class.java)
                    .createNotificationChannel(channel)
            }
        }

        private fun buildNotification(
            context: Context,
            microphone: Boolean,
            gps: Boolean,
        ): Notification {
            val active = buildList {
                if (microphone) add("audio")
                if (gps) add("GPS")
            }
            val text = if (active.isEmpty()) {
                "Capture OBD en cours"
            } else {
                "Capture OBD en cours (${active.joinToString(" + ")})"
            }
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("EV Data")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        0,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .build()
        }
    }
}

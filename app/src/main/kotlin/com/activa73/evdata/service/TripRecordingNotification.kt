package com.activa73.evdata.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.activa73.evdata.MainActivity

internal const val TRIP_RECORDING_CHANNEL_ID = "trip_recording"

internal fun createTripNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            TRIP_RECORDING_CHANNEL_ID,
            "Enregistrement trajet",
            NotificationManager.IMPORTANCE_LOW,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

internal fun buildTripNotification(context: Context, message: String): Notification =
    NotificationCompat.Builder(context, TRIP_RECORDING_CHANNEL_ID)
        .setContentTitle("EV Data")
        .setContentText(message)
        .setSmallIcon(android.R.drawable.ic_dialog_map)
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

package com.activa73.evdata.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.activa73.evdata.MainActivity

internal const val TRIP_AUTO_START_CHANNEL_ID = "trip_auto_start"
internal const val TRIP_AUTO_START_NOTIFICATION_ID = 2002

internal fun createTripAutoStartNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            TRIP_AUTO_START_CHANNEL_ID,
            "Démarrage automatique des trajets",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Alertes lorsque le démarrage automatique d'un trajet est bloqué."
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

internal fun postTripAutoStartFailureNotification(context: Context, message: String) {
    createTripAutoStartNotificationChannel(context)
    val manager = NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return
    val notification = NotificationCompat.Builder(context, TRIP_AUTO_START_CHANNEL_ID)
        .setContentTitle("Trajet non démarré automatiquement")
        .setContentText(message)
        .setStyle(NotificationCompat.BigTextStyle().bigText(message))
        .setSmallIcon(android.R.drawable.ic_dialog_alert)
        .setCategory(NotificationCompat.CATEGORY_ERROR)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        .build()
    runCatching { manager.notify(TRIP_AUTO_START_NOTIFICATION_ID, notification) }
}

internal fun clearTripAutoStartFailureNotification(context: Context) {
    runCatching {
        NotificationManagerCompat.from(context).cancel(TRIP_AUTO_START_NOTIFICATION_ID)
    }
}

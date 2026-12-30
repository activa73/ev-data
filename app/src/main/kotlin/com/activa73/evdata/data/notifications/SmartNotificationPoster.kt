package com.activa73.evdata.data.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.activa73.evdata.MainActivity

internal const val CHARGE_ALERT_CHANNEL_ID = "ev_charge_alerts"
internal const val PLUG_REMINDER_CHANNEL_ID = "ev_plug_reminder"
internal const val CHARGE_ALERT_NOTIFICATION_ID = 3001
internal const val LOW_BATTERY_NOTIFICATION_ID = 3002
internal const val PLUG_REMINDER_NOTIFICATION_ID = 3003

internal object SmartNotificationPoster {

    fun postSocTargetReached(
        context: Context,
        batteryPct: Int,
        targetPct: Int,
    ) {
        post(
            context = context,
            channelId = CHARGE_ALERT_CHANNEL_ID,
            notificationId = CHARGE_ALERT_NOTIFICATION_ID,
            title = "Cible de charge atteinte",
            text = "Batterie : $batteryPct % (cible $targetPct %).",
        )
    }

    fun postChargeComplete(
        context: Context,
        batteryPct: Int?,
    ) {
        val detail = batteryPct?.let { "Batterie : $it %." } ?: "La charge est terminée."
        post(
            context = context,
            channelId = CHARGE_ALERT_CHANNEL_ID,
            notificationId = CHARGE_ALERT_NOTIFICATION_ID,
            title = "Charge terminée",
            text = detail,
        )
    }

    fun postLowBattery(
        context: Context,
        batteryPct: Int,
        thresholdPct: Int,
    ) {
        post(
            context = context,
            channelId = CHARGE_ALERT_CHANNEL_ID,
            notificationId = LOW_BATTERY_NOTIFICATION_ID,
            title = "Batterie faible",
            text = "Batterie à $batteryPct % (seuil $thresholdPct %).",
        )
    }

    fun cancelLowBattery(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(LOW_BATTERY_NOTIFICATION_ID)
        }
    }

    fun postPlugReminder(context: Context) {
        post(
            context = context,
            channelId = PLUG_REMINDER_CHANNEL_ID,
            notificationId = PLUG_REMINDER_NOTIFICATION_ID,
            title = "Pensez à brancher le véhicule",
            text = "Le véhicule est stationné à domicile et n'est pas branché.",
        )
    }

    private fun post(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        text: String,
    ) {
        ensureChannel(context, channelId)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        runCatching { manager.notify(notificationId, notification) }
    }

    private fun ensureChannel(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val name = when (channelId) {
            PLUG_REMINDER_CHANNEL_ID -> "Rappel de branchement"
            else -> "Charge et batterie"
        }
        val description = when (channelId) {
            PLUG_REMINDER_CHANNEL_ID -> "Rappel lorsque le véhicule est à domicile et non branché."
            else -> "Charge terminée, cible de charge atteinte et batterie faible."
        }
        val channel = NotificationChannel(
            channelId,
            name,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            this.description = description
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

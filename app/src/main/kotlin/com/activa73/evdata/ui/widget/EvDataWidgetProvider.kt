package com.activa73.evdata.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.activa73.evdata.MainActivity
import com.activa73.evdata.R
import com.activa73.evdata.data.widget.WidgetTelemetry

class EvDataWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            WidgetRefreshScheduling.requestRefresh(context)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        WidgetUpdateScheduling.requestUpdate(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateScheduling.requestUpdate(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetUpdateScheduling.requestUpdate(context)
    }

    companion object {
        const val ACTION_REFRESH = "com.activa73.evdata.action.REFRESH_WIDGET"

        fun updateAllWidgets(
            context: Context,
            data: WidgetTelemetry,
            tripActive: Boolean,
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val widgetIds = manager.getAppWidgetIds(
                ComponentName(context, EvDataWidgetProvider::class.java),
            )
            if (widgetIds.isEmpty()) return
            widgetIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, buildViews(context, data, tripActive))
            }
        }

        private fun buildViews(
            context: Context,
            data: WidgetTelemetry,
            tripActive: Boolean,
        ): RemoteViews = RemoteViews(context.packageName, R.layout.widget_ev_data).apply {
            setTextViewText(R.id.widget_battery, widgetBatteryText(data))
            setTextViewText(R.id.widget_range, widgetRangeText(data))
            setTextViewText(R.id.widget_status, widgetStatusText(data, tripActive))
            val battery = data.batteryPct
            setProgressBar(
                R.id.widget_battery_progress,
                100,
                battery?.coerceIn(0, 100) ?: 0,
                battery == null,
            )
            setViewVisibility(
                R.id.widget_battery_progress,
                if (battery == null) View.INVISIBLE else View.VISIBLE,
            )
            setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
            setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(context))
        }

        private fun refreshIntent(context: Context): PendingIntent {
            val intent = Intent(context, EvDataWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            return PendingIntent.getBroadcast(
                context,
                3,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun openAppIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

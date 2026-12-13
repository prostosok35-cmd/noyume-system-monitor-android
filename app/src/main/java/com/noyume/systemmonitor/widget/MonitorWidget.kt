package com.noyume.systemmonitor.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.noyume.systemmonitor.MainActivity
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.monitor.BatteryMonitor
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorState

/**
 * Home-screen widget: level, current, temperature and voltage.
 *
 * MonitoringService asks for an update on every sensor tick, but the widget
 * redraws at most once in [MIN_INTERVAL_MS], so the launcher is not flooded.
 * Without the service the widget reads the battery on its own.
 */
class MonitorWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val views = buildViews(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        lastUpdateAt = System.currentTimeMillis()
    }

    companion object {

        private const val MIN_INTERVAL_MS = 8_000L
        private var lastUpdateAt = 0L

        /** Called by the service; [force] ignores the interval, for example on plug. */
        fun update(context: Context, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastUpdateAt < MIN_INTERVAL_MS) return

            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, MonitorWidget::class.java))
            if (ids.isEmpty()) return

            lastUpdateAt = now
            val views = buildViews(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_monitor)
            val snapshot = MonitorState.snapshot.value
            val status = snapshot.battery
                ?: runCatching { BatteryMonitor.read(context) }.getOrNull()
            val insights = snapshot.insights
            val unknown = context.getString(R.string.value_unknown)

            val level = insights.level
                ?.let { Formats.decimal(it, 1) + "%" }
                ?: status?.levelPercent?.let { "$it%" }
                ?: unknown
            views.setTextViewText(R.id.widget_level, level)

            views.setTextViewText(
                R.id.widget_state,
                when {
                    status == null -> unknown
                    status.isCharging -> context.getString(R.string.battery_charging)
                    else -> context.getString(R.string.battery_discharging)
                }
            )

            val current = insights.currentMilliAmps
                ?.let { context.getString(R.string.battery_current, it) }
                ?: status?.currentAmperes
                    ?.let { context.getString(R.string.battery_current, (it * 1000f).toInt()) }
                ?: unknown
            views.setTextViewText(R.id.widget_current, current)

            views.setTextViewText(
                R.id.widget_temperature,
                status?.temperatureCelsius
                    ?.let {
                        context.getString(
                            R.string.battery_temperature,
                            Formats.decimal(it.toDouble(), 1)
                        )
                    }
                    ?: unknown
            )

            views.setTextViewText(
                R.id.widget_voltage,
                status?.voltageVolts
                    ?.let {
                        context.getString(
                            R.string.battery_voltage,
                            Formats.decimal(it.toDouble(), 2)
                        )
                    }
                    ?: unknown
            )

            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            return views
        }

        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

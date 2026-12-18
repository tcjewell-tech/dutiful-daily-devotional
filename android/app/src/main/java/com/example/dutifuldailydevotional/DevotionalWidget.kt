package com.example.dutifuldailydevotional

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import com.example.dutifuldailydevotional.data.content.AssetContentRepository
import com.example.dutifuldailydevotional.data.content.DevotionalProvider
import com.example.dutifuldailydevotional.data.storage.SharedPreferencesRepository
import com.example.dutifuldailydevotional.widget.WidgetContent
import com.example.dutifuldailydevotional.widget.WidgetContentMapper
import com.example.dutifuldailydevotional.widget.WidgetLayoutKind
import java.time.ZonedDateTime

class DevotionalWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_MIDNIGHT_REFRESH, Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAll(context)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context, manager, ids)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        refresh(context, manager, intArrayOf(appWidgetId), newOptions)
    }

    override fun onDisabled(context: Context) {
        updateAlarm(context, enabled = false)
    }

    companion object {
        internal const val ACTION_MIDNIGHT_REFRESH = "com.example.dutifuldailydevotional.action.MIDNIGHT_REFRESH"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private const val MIN_DP = 110

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DevotionalWidget::class.java))
            refresh(context, manager, ids)
        }

        private fun updateAlarm(context: Context, enabled: Boolean) {
            try {
                val alarms = context.getSystemService(AlarmManager::class.java) ?: return
                val refresh = PendingIntent.getBroadcast(
                    context, 0, Intent(context, DevotionalWidget::class.java).setAction(ACTION_MIDNIGHT_REFRESH), FLAGS,
                )
                if (enabled) {
                    val midnight = DevotionalProvider.nextMidnightEpochMillis(ZonedDateTime.now())
                    alarms.set(AlarmManager.RTC, midnight, refresh)
                } else {
                    alarms.cancel(refresh)
                }
            } catch (_: RuntimeException) {
                // The periodic provider update still works if the system rejects the alarm.
            }
        }

        private fun buildViews(
            context: Context,
            content: WidgetContent,
            open: PendingIntent,
            placeholder: Boolean,
        ): RemoteViews {
            val layout = when (content.layoutKind) {
                WidgetLayoutKind.DISCREET -> R.layout.widget_devotional_discreet
                WidgetLayoutKind.SMALL -> R.layout.widget_devotional_small
                WidgetLayoutKind.MEDIUM -> R.layout.widget_devotional_medium
            }
            return RemoteViews(context.packageName, layout).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.widget_theme, content.theme)
                if (content.layoutKind == WidgetLayoutKind.DISCREET) {
                    // Restore the normal theme size if a host reuses the setup view.
                    setTextViewTextSize(R.id.widget_theme, TypedValue.COMPLEX_UNIT_SP, if (placeholder) 12f else 18f)
                }
                content.reference?.let { setTextViewText(R.id.widget_reference, it) }
                content.passage?.let { setTextViewText(R.id.widget_passage, it) }
            }
        }

        private fun refresh(context: Context, manager: AppWidgetManager, ids: IntArray, resized: Bundle? = null) {
            if (ids.isEmpty()) return
            val preferences = SharedPreferencesRepository(context).currentPreferences()
            val devotional = preferences.selectedTradition?.let { AssetContentRepository(context).todaySync(it) }
            val openToday = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("dutifuldevotional://today")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val open = PendingIntent.getActivity(context, 0, openToday, FLAGS)
            val title = context.getString(R.string.widget_placeholder_title)
            val body = context.getString(R.string.widget_placeholder_body)

            for (id in ids) {
                val options = resized ?: manager.getAppWidgetOptions(id)
                val keyguard = options.getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY) ==
                    AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD

                fun views(width: Int, height: Int): RemoteViews {
                    val content = WidgetContentMapper.map(
                        devotional, preferences.discreetWidget, keyguard, width, height, title, body,
                    )
                    return buildViews(context, content, open, placeholder = devotional == null)
                }

                val widget = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val wide = WidgetContentMapper.WIDE_WIDTH_DP
                    RemoteViews(
                        mapOf(
                            SizeF(MIN_DP.toFloat(), MIN_DP.toFloat()) to views(MIN_DP, MIN_DP),
                            SizeF(wide.toFloat(), MIN_DP.toFloat()) to views(wide, MIN_DP),
                        ),
                    )
                } else {
                    views(
                        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, MIN_DP),
                        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, MIN_DP),
                    )
                }
                manager.updateAppWidget(id, widget)
            }
            updateAlarm(context, enabled = true)
        }
    }
}

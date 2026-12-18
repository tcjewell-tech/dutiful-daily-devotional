package com.example.dutifuldailydevotional

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.net.toUri
import com.example.dutifuldailydevotional.data.content.DevotionalProvider
import com.example.dutifuldailydevotional.model.Tradition
import com.example.dutifuldailydevotional.ui.AppDependencies
import com.example.dutifuldailydevotional.widget.WidgetContent
import com.example.dutifuldailydevotional.widget.WidgetContentMapper
import com.example.dutifuldailydevotional.widget.WidgetLayoutKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import java.time.ZonedDateTime

class DevotionalWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            midnightAction(context), Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val app = context.applicationContext
                runAsync { updateAll(app) }
            }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext
        val copy = ids.copyOf()
        runAsync { refresh(app, AppWidgetManager.getInstance(app), copy) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val app = context.applicationContext
        val optionsCopy = Bundle(newOptions)
        runAsync { refresh(app, AppWidgetManager.getInstance(app), intArrayOf(appWidgetId), optionsCopy) }
    }

    override fun onDisabled(context: Context) {
        updateAlarm(context.applicationContext, enabled = false)
    }

    private fun runAsync(work: () -> Unit) {
        val pending = goAsync()
        IO_EXECUTOR.execute {
            try {
                work()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private const val MIN_DP = 110
        private val IO_EXECUTOR = Dispatchers.IO.asExecutor()

        private fun midnightAction(context: Context) = "${context.packageName}.action.MIDNIGHT_REFRESH"

        fun updateAll(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, DevotionalWidget::class.java))
            refresh(app, manager, ids)
        }

        private fun updateAlarm(context: Context, enabled: Boolean) {
            try {
                val alarms = context.getSystemService(AlarmManager::class.java) ?: return
                val intent = Intent(context, DevotionalWidget::class.java).setAction(midnightAction(context))
                if (enabled) {
                    val refresh = PendingIntent.getBroadcast(context, 0, intent, FLAGS)
                    val midnight = DevotionalProvider.nextMidnightEpochMillis(ZonedDateTime.now())
                    alarms.set(AlarmManager.RTC, midnight, refresh)
                } else {
                    val existing = PendingIntent.getBroadcast(
                        context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
                    )
                    if (existing != null) {
                        alarms.cancel(existing)
                        existing.cancel()
                    }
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
            val app = context.applicationContext
            val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val tradition = Tradition.fromKey(settings.getString("selectedTradition", null))
            val discreetWidget = settings.getBoolean("discreetWidget", true)
            val devotional = tradition?.let { AppDependencies.get(app).content.todaySync(it) }
            val openToday = Intent(app, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = "dutifuldevotional://today".toUri()
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val open = PendingIntent.getActivity(app, 0, openToday, FLAGS)
            val title = app.getString(R.string.widget_placeholder_title)
            val body = app.getString(R.string.widget_placeholder_body)

            for (id in ids) {
                val options = resized ?: manager.getAppWidgetOptions(id)

                fun views(width: Int, height: Int): RemoteViews {
                    val content = WidgetContentMapper.map(devotional, discreetWidget, width, height, title, body)
                    return buildViews(app, content, open, placeholder = devotional == null)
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
            updateAlarm(app, enabled = true)
        }
    }
}

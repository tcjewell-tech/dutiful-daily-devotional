package com.example.dutifuldailydevotional.data.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.dutifuldailydevotional.data.content.DevotionalProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime

class CurrentDateObserver(
    context: Context,
    private val clock: () -> LocalDate = { LocalDate.now() },
    private val nowMillis: () -> ZonedDateTime = { ZonedDateTime.now() },
) : DefaultLifecycleObserver {
    private val app = context.applicationContext
    private val date = MutableStateFlow(clock())
    val currentDate = date.asStateFlow()

    private var startedOwner: LifecycleOwner? = null
    private var waiter: Job? = null
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    override fun onStart(owner: LifecycleOwner) {
        if (startedOwner == null) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        startedOwner = owner
        refresh()
    }

    override fun onResume(owner: LifecycleOwner) = refresh()

    private fun refresh() {
        date.value = clock()
        waiter?.cancel()
        waiter = startedOwner?.lifecycleScope?.launch {
            while (isActive) {
                val now = nowMillis()
                delay(DevotionalProvider.nextMidnightEpochMillis(now) - now.toInstant().toEpochMilli())
                date.value = clock()
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        waiter?.cancel()
        waiter = null
        if (startedOwner == null) return
        startedOwner = null
        try {
            app.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered.
        }
    }
}

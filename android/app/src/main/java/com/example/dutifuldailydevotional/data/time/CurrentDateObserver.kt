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

    private val activeOwners = linkedSetOf<LifecycleOwner>()
    private var waiterOwner: LifecycleOwner? = null
    private var waiter: Job? = null
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh(forceRestartWaiter = true)
    }

    override fun onStart(owner: LifecycleOwner) {
        if (activeOwners.isEmpty()) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        activeOwners.add(owner)
        refresh(forceRestartWaiter = waiterOwner == null || waiter?.isActive != true)
    }

    override fun onResume(owner: LifecycleOwner) = refresh(forceRestartWaiter = false)

    private fun refresh(forceRestartWaiter: Boolean) {
        val updated = clock()
        val dateChanged = date.value != updated
        date.value = updated
        if (!forceRestartWaiter && !dateChanged && waiter?.isActive == true) return
        val host = activeOwners.lastOrNull() ?: return
        waiter?.cancel()
        waiterOwner = host
        waiter = host.lifecycleScope.launch {
            while (isActive) {
                val now = nowMillis()
                val delayMs = (DevotionalProvider.nextMidnightEpochMillis(now) - now.toInstant().toEpochMilli())
                    .coerceAtLeast(100L) + 50L
                delay(delayMs)
                date.value = clock()
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (!activeOwners.remove(owner)) return
        if (activeOwners.isEmpty()) {
            waiter?.cancel()
            waiter = null
            waiterOwner = null
            try {
                app.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
        } else if (waiterOwner == owner) {
            waiter?.cancel()
            waiter = null
            waiterOwner = null
            refresh(forceRestartWaiter = true)
        }
    }
}

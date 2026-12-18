package com.example.dutifuldailydevotional

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.dutifuldailydevotional.model.DeepLink
import com.example.dutifuldailydevotional.ui.AppDependencies
import com.example.dutifuldailydevotional.ui.AppViewModel
import com.example.dutifuldailydevotional.ui.navigation.DutifulApp
import com.example.dutifuldailydevotional.ui.theme.DutifulTheme
import com.example.dutifuldailydevotional.ui.theme.isDark
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels { AppViewModel.Factory }
    private var pendingDeepLink by mutableStateOf<DeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        // Until the manifest launches with the splash theme, nothing hands over to the app's window theme.
        setTheme(R.style.Theme_DutifulDailyDevotional)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Before Android 11 the keyboard only reports its height in this mode, and the note field needs it.
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        lifecycle.addObserver(AppDependencies.get(this).dateObserver)
        // Hold the splash for the few milliseconds the first reading takes, so the first frame is the reading.
        splash.setKeepOnScreenCondition { viewModel.isLoadingToday.value }

        // Starts on this call, so the window is already secure (or not) before its first frame.
        lifecycleScope.launch {
            viewModel.preferences.map { it.screenPrivacyEnabled }.distinctUntilChanged().collect { secure ->
                if (secure) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        // A recreated activity still holds the intent it was first launched with: do not replay its link.
        if (savedInstanceState == null) pendingDeepLink = DeepLink.parse(intent?.dataString)

        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val dark = preferences.themeMode.isDark()
            // The bar icons follow the app's theme, which the user can set apart from the system's.
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
            }
            DutifulTheme(
                themeMode = preferences.themeMode,
                useDynamicColor = preferences.useDynamicColor,
                readingFont = preferences.readingFont,
                readingTextSize = preferences.readingTextSize,
            ) {
                DutifulApp(viewModel, pendingDeepLink, onDeepLinkHandled = { pendingDeepLink = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLink.parse(intent.dataString)?.let { pendingDeepLink = it }
    }

    override fun onStop() {
        // The process can be killed any time after this, so a note still waiting on its debounce is written now.
        viewModel.flushPendingNotes()
        super.onStop()
    }

    private companion object {
        // The scrims enableEdgeToEdge() uses by default behind three-button navigation.
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}

package com.example.dutifuldailydevotional.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.dutifuldailydevotional.model.ReadingFont
import com.example.dutifuldailydevotional.model.ReadingTextSize
import com.example.dutifuldailydevotional.model.ThemeMode

/** Whether [this] resolves to the dark palette right now. Also drives the system bar icon colors. */
@Composable
@ReadOnlyComposable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * App theme. Wallpaper colors are used only when [useDynamicColor] is on and the device has them
 * (Android 12+); otherwise the app's own parchment (light) or slate (dark) palette applies.
 */
@Composable
fun DutifulTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = true,
    readingFont: ReadingFont = ReadingFont.SERIF,
    readingTextSize: ReadingTextSize = ReadingTextSize.DEFAULT,
    content: @Composable () -> Unit,
) {
    val dark = themeMode.isDark()
    val serifReading = readingFont == ReadingFont.SERIF
    val colors = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            remember(context, dark, configuration) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
        }
        dark -> DutifulDarkColors
        else -> DutifulLightColors
    }
    val scale = clampTextScale(readingTextSize.multiplier)
    val typography = remember(serifReading, scale) { dutifulTypography(serifReading, scale) }
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

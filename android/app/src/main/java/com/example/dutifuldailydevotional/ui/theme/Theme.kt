package com.example.dutifuldailydevotional.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

enum class ThemePaletteMode { SYSTEM, LIGHT, DARK }

/** The reading choices in effect, for screens that size or space their own text (verse numbers, margins). */
@Immutable
data class ReadingStyle(val serif: Boolean = true, val textScale: Float = 1f)

val LocalReadingStyle = staticCompositionLocalOf { ReadingStyle() }

/**
 * App theme. Wallpaper colors are used only when [useDynamicColor] is on and the device has them
 * (Android 12+); otherwise the app's own parchment (light) or slate (dark) palette applies.
 */
@Composable
fun DutifulTheme(
    paletteMode: ThemePaletteMode = ThemePaletteMode.SYSTEM,
    useDynamicColor: Boolean = false,
    serifReading: Boolean = true,
    textScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val dark = when (paletteMode) {
        ThemePaletteMode.SYSTEM -> isSystemInDarkTheme()
        ThemePaletteMode.LIGHT -> false
        ThemePaletteMode.DARK -> true
    }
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
    val scale = clampTextScale(textScale)
    val typography = remember(serifReading, scale) { dutifulTypography(serifReading, scale) }
    CompositionLocalProvider(LocalReadingStyle provides ReadingStyle(serifReading, scale)) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}

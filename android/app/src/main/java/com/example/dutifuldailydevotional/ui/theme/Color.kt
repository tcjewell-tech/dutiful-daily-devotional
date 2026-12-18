package com.example.dutifuldailydevotional.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Every text role has at least 4.5:1 contrast on every surface tone (WCAG AA); outlines have at least 3:1.
// Surface and ink match res/values/colors.xml, so the launch window and the first frame agree.

/** Warm parchment: cream paper, charcoal ink, brass and slate accents. */
internal val DutifulLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF6B4F1D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF1DFB4),
    onPrimaryContainer = Color(0xFF2A1E00),
    inversePrimary = Color(0xFFE2C481),
    secondary = Color(0xFF4B5B66),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E2EA),
    onSecondaryContainer = Color(0xFF111D25),
    tertiary = Color(0xFF466050),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD3E6D6),
    onTertiaryContainer = Color(0xFF0C2013),
    background = Color(0xFFFBF6EC),
    onBackground = Color(0xFF2B2722),
    surface = Color(0xFFFBF6EC),
    onSurface = Color(0xFF2B2722),
    surfaceVariant = Color(0xFFEBE2D0),
    onSurfaceVariant = Color(0xFF564F42),
    surfaceTint = Color(0xFF6B4F1D),
    inverseSurface = Color(0xFF36322C),
    inverseOnSurface = Color(0xFFF6EFE2),
    error = Color(0xFFA3362B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DAD4),
    onErrorContainer = Color(0xFF3A0906),
    outline = Color(0xFF7E7566),
    outlineVariant = Color(0xFFD3C9B6),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFBF6EC),
    surfaceDim = Color(0xFFE0D9CB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F0E4),
    surfaceContainer = Color(0xFFF1EADC),
    surfaceContainerHigh = Color(0xFFEBE4D5),
    surfaceContainerHighest = Color(0xFFE5DECF),
)

/** Calm night: slate and charcoal, warm ivory ink, soft amber and sage accents. */
internal val DutifulDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFE2C481),
    onPrimary = Color(0xFF3B2D05),
    primaryContainer = Color(0xFF554215),
    onPrimaryContainer = Color(0xFFF7E2B0),
    inversePrimary = Color(0xFF6B4F1D),
    secondary = Color(0xFFA9C7B1),
    onSecondary = Color(0xFF16301F),
    secondaryContainer = Color(0xFF2F4636),
    onSecondaryContainer = Color(0xFFC8E3CE),
    tertiary = Color(0xFFB4C7D6),
    onTertiary = Color(0xFF1F303C),
    tertiaryContainer = Color(0xFF364753),
    onTertiaryContainer = Color(0xFFD3E4F1),
    background = Color(0xFF171A1D),
    onBackground = Color(0xFFEDE6D8),
    surface = Color(0xFF171A1D),
    onSurface = Color(0xFFEDE6D8),
    surfaceVariant = Color(0xFF3A3F44),
    onSurfaceVariant = Color(0xFFC6C2B8),
    surfaceTint = Color(0xFFE2C481),
    inverseSurface = Color(0xFFEDE6D8),
    inverseOnSurface = Color(0xFF2E2B27),
    error = Color(0xFFF2B8B0),
    onError = Color(0xFF5A1610),
    errorContainer = Color(0xFF7A2A22),
    onErrorContainer = Color(0xFFFBDAD5),
    outline = Color(0xFF928E85),
    outlineVariant = Color(0xFF43484D),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF3A3E43),
    surfaceDim = Color(0xFF171A1D),
    surfaceContainerLowest = Color(0xFF111417),
    surfaceContainerLow = Color(0xFF1D2125),
    surfaceContainer = Color(0xFF212529),
    surfaceContainerHigh = Color(0xFF2B3034),
    surfaceContainerHighest = Color(0xFF363B40),
)

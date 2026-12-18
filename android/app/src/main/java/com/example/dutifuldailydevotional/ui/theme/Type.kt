package com.example.dutifuldailydevotional.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

const val MIN_TEXT_SCALE = 0.85f
const val MAX_TEXT_SCALE = 1.5f

/** Keeps a stored text scale inside the range the layouts are built for; a corrupt value falls back to 1. */
fun clampTextScale(textScale: Float): Float =
    if (textScale.isNaN()) 1f else textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)

/**
 * Reading styles (headline, title, bodyLarge) take the chosen font and [textScale].
 * Labels and the smaller body styles stay sans-serif at their normal size, so bars and buttons keep their layout.
 * Sizes stay in sp, so the system font size setting multiplies on top of [textScale].
 */
fun dutifulTypography(serifReading: Boolean, textScale: Float): Typography {
    val base = Typography()
    val family = if (serifReading) FontFamily.Serif else FontFamily.SansSerif
    val scale = clampTextScale(textScale)
    fun TextStyle.reading() = copy(fontFamily = family, fontSize = fontSize * scale, lineHeight = lineHeight * scale)
    return base.copy(
        headlineLarge = base.headlineLarge.reading(),
        headlineMedium = base.headlineMedium.reading(),
        headlineSmall = base.headlineSmall.reading(),
        titleLarge = base.titleLarge.reading(),
        titleMedium = base.titleMedium.reading(),
        titleSmall = base.titleSmall.reading(),
        // Long-form text: a little larger and more open than the Material default (16/24).
        bodyLarge = base.bodyLarge.copy(fontSize = 17.sp, lineHeight = 27.sp, letterSpacing = 0.2.sp).reading(),
    )
}

package com.example.dutifuldailydevotional.model

import androidx.compose.runtime.Immutable

enum class ThemeMode(val key: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class ReadingFont(val key: String) {
    SERIF("serif"), SANS_SERIF("sans_serif");

    companion object {
        fun fromKey(key: String?): ReadingFont = entries.firstOrNull { it.key == key } ?: SERIF
    }
}

enum class ReadingTextSize(val key: String, val multiplier: Float) {
    SMALL("small", 0.9f), DEFAULT("default", 1.0f), LARGE("large", 1.15f), EXTRA_LARGE("extra_large", 1.3f);

    companion object {
        fun fromKey(key: String?): ReadingTextSize = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

@Immutable
data class AppPreferences(
    val selectedTradition: Tradition? = null,
    val discreetWidget: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val readingFont: ReadingFont = ReadingFont.SERIF,
    val readingTextSize: ReadingTextSize = ReadingTextSize.DEFAULT,
    val screenPrivacyEnabled: Boolean = false,
)

package com.example.dutifuldailydevotional.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.dutifuldailydevotional.model.AppPreferences
import com.example.dutifuldailydevotional.model.ReadingFont
import com.example.dutifuldailydevotional.model.ReadingTextSize
import com.example.dutifuldailydevotional.model.ThemeMode
import com.example.dutifuldailydevotional.model.Tradition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface PreferencesRepository {
    val preferences: StateFlow<AppPreferences>
    fun currentPreferences(): AppPreferences
    fun setTradition(tradition: Tradition?)
    fun setDiscreetWidget(enabled: Boolean)
    fun setThemeMode(mode: ThemeMode)
    fun setUseDynamicColor(enabled: Boolean)
    fun setReadingFont(font: ReadingFont)
    fun setReadingTextSize(size: ReadingTextSize)
    fun setScreenPrivacyEnabled(enabled: Boolean)
}

class SharedPreferencesRepository(context: Context) : PreferencesRepository {
    private val settings = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    override val preferences = state.asStateFlow()

    private fun read() = AppPreferences(
        selectedTradition = Tradition.fromKey(settings.getString("selectedTradition", null)),
        discreetWidget = settings.getBoolean("discreetWidget", true),
        themeMode = ThemeMode.fromKey(settings.getString("themeMode", null)),
        useDynamicColor = settings.getBoolean("useDynamicColor", true),
        readingFont = ReadingFont.fromKey(settings.getString("readingFont", null)),
        readingTextSize = ReadingTextSize.fromKey(settings.getString("readingTextSize", null)),
        screenPrivacyEnabled = settings.getBoolean("screenPrivacyEnabled", false),
    )

    override fun currentPreferences() = state.value

    @Synchronized
    private fun update(change: SharedPreferences.Editor.() -> Unit) {
        settings.edit(action = change)
        state.value = read()
    }

    override fun setTradition(tradition: Tradition?) = update { putString("selectedTradition", tradition?.key) }
    override fun setDiscreetWidget(enabled: Boolean) = update { putBoolean("discreetWidget", enabled) }
    override fun setThemeMode(mode: ThemeMode) = update { putString("themeMode", mode.key) }
    override fun setUseDynamicColor(enabled: Boolean) = update { putBoolean("useDynamicColor", enabled) }
    override fun setReadingFont(font: ReadingFont) = update { putString("readingFont", font.key) }
    override fun setReadingTextSize(size: ReadingTextSize) = update { putString("readingTextSize", size.key) }
    override fun setScreenPrivacyEnabled(enabled: Boolean) = update { putBoolean("screenPrivacyEnabled", enabled) }
}

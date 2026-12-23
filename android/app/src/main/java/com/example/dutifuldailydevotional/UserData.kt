package com.example.dutifuldailydevotional

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * App-private storage (excluded from backup and device transfer in the manifest).
 * The widget reads only the selected tradition, never favorites or notes.
 */
class UserData internal constructor(
    private val settings: SharedPreferences,
    private val data: SharedPreferences,
) {
    constructor(context: Context) : this(
        settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE),
        data = context.getSharedPreferences("user_data", Context.MODE_PRIVATE),
    )

    var tradition: Tradition?
        get() = Tradition.fromKey(settings.getString(KEY_TRADITION, null))
        set(value) = settings.edit { putString(KEY_TRADITION, value?.key) }

    /** Setting it back to false replays the walkthrough. */
    var hasSeenOrientation: Boolean
        get() = settings.getBoolean(KEY_HAS_SEEN_ORIENTATION, false)
        set(value) = settings.edit { putBoolean(KEY_HAS_SEEN_ORIENTATION, value) }

    fun isFavorite(id: String): Boolean = data.contains(FAVORITE + id)

    fun setFavorite(id: String, favorite: Boolean) {
        data.edit {
            if (favorite) putLong(FAVORITE + id, System.currentTimeMillis()) else remove(FAVORITE + id)
        }
    }

    /** Favorite ids, newest first. */
    fun favorites(): List<String> = data.all
        .filterKeys { it.startsWith(FAVORITE) }
        .entries.sortedByDescending { it.value as? Long ?: 0L }
        .map { it.key.removePrefix(FAVORITE) }

    fun note(id: String): String = data.getString(NOTE + id, "") ?: ""

    fun setNote(id: String, text: String) {
        data.edit {
            if (text.isEmpty()) remove(NOTE + id) else putString(NOTE + id, text)
        }
    }

    private companion object {
        const val KEY_TRADITION = "selectedTradition"
        const val KEY_HAS_SEEN_ORIENTATION = "hasSeenOrientation"
        const val FAVORITE = "favorite:"
        const val NOTE = "note:"
    }
}

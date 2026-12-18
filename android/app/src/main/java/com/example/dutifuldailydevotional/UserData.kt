package com.example.dutifuldailydevotional

import android.content.Context
import com.example.dutifuldailydevotional.data.storage.LocalUserDataRepository
import com.example.dutifuldailydevotional.data.storage.SharedPreferencesRepository
import kotlinx.coroutines.runBlocking

/** Temporary synchronous bridge. The widget only opens settings. */
class UserData(context: Context) {
    private val app = context.applicationContext
    private val settings = SharedPreferencesRepository(app)
    private val data by lazy { privateData(app) }

    var tradition: Tradition?
        get() = settings.currentPreferences().selectedTradition
        set(value) = settings.setTradition(value)

    fun isFavorite(id: String) = id in favorites()

    fun favorites(): List<String> = runBlocking {
        data.awaitLoaded()
        data.favorites.value.map { it.devotionalId }
    }

    fun setFavorite(id: String, favorite: Boolean) = runBlocking { data.setFavorite(id, favorite) }
    fun note(id: String) = runBlocking { data.getNote(id) }
    fun setNote(id: String, text: String) = runBlocking { data.setNote(id, text) }

    private companion object {
        private var instance: LocalUserDataRepository? = null

        @Synchronized
        fun privateData(context: Context) =
            instance ?: LocalUserDataRepository(context).also { instance = it }
    }
}

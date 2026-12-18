package com.example.dutifuldailydevotional.data.storage

import android.content.Context
import androidx.core.content.edit
import com.example.dutifuldailydevotional.model.FavoriteRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface UserDataRepository {
    val favorites: StateFlow<List<FavoriteRecord>>
    val notedIds: StateFlow<Set<String>>
    val isUsingInMemoryFallback: StateFlow<Boolean>
    suspend fun getNote(devotionalId: String): String
    suspend fun setFavorite(devotionalId: String, favorite: Boolean)
    suspend fun setNote(devotionalId: String, text: String)
    suspend fun clearAllPrivateData()
}

internal interface LegacyData {
    fun read(): Map<String, *>
    fun clear()
}

private class LegacyPreferences(private val app: Context) : LegacyData {
    private val prefs by lazy { app.getSharedPreferences("user_data", Context.MODE_PRIVATE) }

    override fun read() = prefs.all
    override fun clear() = prefs.edit(commit = true) { clear() }
}

class LocalUserDataRepository internal constructor(
    private val store: PrivateDataStore,
    private val cipher: NoteCipher,
    private val ioDispatcher: CoroutineDispatcher,
    private val legacy: LegacyData? = null,
    private val now: () -> Long = System::currentTimeMillis,
) : UserDataRepository {
    constructor(
        context: Context,
        cipher: NoteCipher = AndroidKeyStoreCipher(),
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(UserDataDatabase(context), cipher, ioDispatcher, LegacyPreferences(context.applicationContext))

    private val favoriteState = MutableStateFlow<List<FavoriteRecord>>(emptyList())
    private val noteState = MutableStateFlow<Set<String>>(emptySet())
    private val fallback = MutableStateFlow(false)
    override val favorites = favoriteState.asStateFlow()
    override val notedIds = noteState.asStateFlow()
    override val isUsingInMemoryFallback = fallback.asStateFlow()

    private val mutex = Mutex()
    private val fallbackFavorites = mutableMapOf<String, Long>()
    // Mirror only notes opened or edited this session. Never decrypt the whole journal at startup.
    private val fallbackNotes = mutableMapOf<String, String>()

    private val startup = CoroutineScope(ioDispatcher).launch {
        val old = protect { legacy?.read() }.orEmpty()
        val oldFavorites = mutableMapOf<String, Long>()
        val oldNotes = mutableMapOf<String, String>()
        for ((key, value) in old) {
            when {
                key.startsWith("favorite:") && value is Long -> oldFavorites[key.removePrefix("favorite:")] = value
                key.startsWith("note:") && value is String && value.isNotEmpty() ->
                    oldNotes[key.removePrefix("note:")] = value
            }
        }
        var imported: Boolean? = false
        if (old.isNotEmpty()) {
            imported = protect {
                store.migrateOnce {
                    oldFavorites.forEach { (id, timestamp) -> store.setFavorite(id, timestamp) }
                    oldNotes.forEach { (id, text) -> store.setNote(id, cipher.encrypt(text), now()) }
                }
            }
            // A prior run may have committed and stopped before clearing the old preferences.
            if (imported != null) protect { legacy?.clear() }
        }
        val saved = protect { store.favorites() }.orEmpty()
        val ids = protect { store.notedIds() }.orEmpty()
        if (fallback.value && imported != false) {
            fallbackFavorites.putAll(oldFavorites)
            fallbackNotes.putAll(oldNotes)
        }
        saved.forEach { fallbackFavorites[it.devotionalId] = it.createdAtMillis }
        publishFavorites()
        noteState.value = ids + fallbackNotes.keys
    }

    internal suspend fun awaitLoaded() = startup.join()

    private fun <T> protect(block: () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // SQLite and Keystore providers can throw both checked and runtime exceptions.
        fallback.value = true
        null
    }

    private suspend fun <T> serialized(block: () -> T): T = withContext(ioDispatcher) {
        awaitLoaded()
        mutex.withLock { block() }
    }

    private fun publishFavorites() {
        favoriteState.value = fallbackFavorites.map { FavoriteRecord(it.key, it.value) }
            .sortedByDescending { it.createdAtMillis }
    }

    override suspend fun getNote(devotionalId: String): String = serialized {
        if (devotionalId !in noteState.value) return@serialized ""
        // Even after a failed write, try to recover previously unopened rows when possible.
        fallbackNotes[devotionalId] ?: protect {
            store.note(devotionalId)?.let(cipher::decrypt)?.also { fallbackNotes[devotionalId] = it }
        }.orEmpty()
    }

    override suspend fun setFavorite(devotionalId: String, favorite: Boolean) = serialized {
        val timestamp = if (favorite) now() else null
        if (!fallback.value) protect { store.setFavorite(devotionalId, timestamp) }
        if (timestamp == null) fallbackFavorites.remove(devotionalId) else fallbackFavorites[devotionalId] = timestamp
        publishFavorites()
    }

    override suspend fun setNote(devotionalId: String, text: String) = serialized {
        if (!fallback.value) protect {
            val payload = if (text.isEmpty()) null else cipher.encrypt(text)
            store.setNote(devotionalId, payload, now())
        }
        if (text.isEmpty()) {
            fallbackNotes.remove(devotionalId)
            noteState.value -= devotionalId
        } else {
            fallbackNotes[devotionalId] = text
            noteState.value += devotionalId
        }
    }

    override suspend fun clearAllPrivateData() = serialized {
        // Attempt both durable erases even if encryption or a previous DB operation failed.
        protect { store.clear() }
        protect { legacy?.clear() }
        fallbackFavorites.clear()
        fallbackNotes.clear()
        favoriteState.value = emptyList()
        noteState.value = emptySet()
    }
}

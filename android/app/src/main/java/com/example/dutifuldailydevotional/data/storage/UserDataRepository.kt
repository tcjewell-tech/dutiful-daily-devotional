package com.example.dutifuldailydevotional.data.storage

import android.content.Context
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
import java.io.IOException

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

    // Intentionally avoid KTX edit(commit = true) because it discards commit()'s boolean return value.
    @Suppress("UseKtx")
    override fun clear() {
        if (!prefs.edit().clear().commit()) {
            throw IOException("Failed to clear legacy preferences")
        }
        app.deleteSharedPreferences("user_data")
    }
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

    @Volatile
    private var dbUnavailable = false

    @Volatile
    private var cipherUnavailable = false

    @Volatile
    private var initialLoadFailed = false

    private val mutex = Mutex()
    private val fallbackFavorites = mutableMapOf<String, Long>()
    // Mirror only notes opened or edited this session. Never decrypt the whole journal at startup.
    private val fallbackNotes = mutableMapOf<String, String>()
    private val dirtyFavorites = mutableSetOf<String>()
    private val dirtyNotes = mutableSetOf<String>()

    private fun updateFallbackFlag() {
        fallback.value = dbUnavailable || cipherUnavailable || initialLoadFailed ||
            dirtyFavorites.isNotEmpty() || dirtyNotes.isNotEmpty()
    }

    private fun flushDirty() {
        for (id in dirtyFavorites.toList()) {
            try {
                store.setFavorite(id, fallbackFavorites[id])
                dirtyFavorites.remove(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                dbUnavailable = true
                break
            }
        }
        for (id in dirtyNotes.toList()) {
            val text = fallbackNotes[id]
            if (text == null) {
                try {
                    store.setNote(id, null, now())
                    dirtyNotes.remove(id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    dbUnavailable = true
                    break
                }
            } else {
                val payload = try {
                    val encrypted = cipher.encrypt(text, id)
                    cipherUnavailable = false
                    encrypted
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    cipherUnavailable = true
                    break
                }
                try {
                    store.setNote(id, payload, now())
                    dirtyNotes.remove(id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    dbUnavailable = true
                    break
                }
            }
        }
    }

    private val startup = CoroutineScope(ioDispatcher).launch {
        val old = trySafe { legacy?.read() }.orEmpty()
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
            val encryptedLegacyNotes = if (oldNotes.isEmpty()) {
                emptyMap()
            } else {
                tryCipher {
                    oldNotes.mapValues { (id, text) -> cipher.encrypt(text, id) }
                }
            }
            if (encryptedLegacyNotes != null) {
                imported = tryDb {
                    store.migrateOnce {
                        oldFavorites.forEach { (id, timestamp) -> store.setFavorite(id, timestamp) }
                        encryptedLegacyNotes.forEach { (id, payload) -> store.setNote(id, payload, now()) }
                    }
                }
            } else {
                imported = null
            }
            // A prior run may have committed and stopped before clearing the old preferences.
            if (imported != null) {
                trySafe { legacy?.clear() }
            }
        }
        val saved = tryDb { store.favorites() }
        val ids = tryDb { store.notedIds() }
        if (saved == null || ids == null) {
            initialLoadFailed = true
        }
        if (fallback.value && imported != false) {
            fallbackFavorites.putAll(oldFavorites)
            fallbackNotes.putAll(oldNotes)
            dirtyFavorites.addAll(oldFavorites.keys)
            dirtyNotes.addAll(oldNotes.keys)
        }
        saved?.forEach { fallbackFavorites[it.devotionalId] = it.createdAtMillis }
        publishFavorites()
        noteState.value = ids.orEmpty() + fallbackNotes.keys
        updateFallbackFlag()
    }

    internal suspend fun awaitLoaded() = startup.join()

    internal fun close() {
        store.close()
    }

    private inline fun <T> trySafe(block: () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private inline fun <T> tryDb(block: () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        dbUnavailable = true
        updateFallbackFlag()
        null
    }

    private inline fun <T> tryCipher(block: () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        cipherUnavailable = true
        updateFallbackFlag()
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
        fallbackNotes[devotionalId]?.let { return@serialized it }
        val payload = tryDb { store.note(devotionalId) } ?: return@serialized ""
        // Isolate a single corrupt row (e.g., bad GCM tag) without latching DB/cipher fallback.
        val decrypted = trySafe { cipher.decrypt(payload, devotionalId) } ?: return@serialized ""
        fallbackNotes[devotionalId] = decrypted
        decrypted
    }

    override suspend fun setFavorite(devotionalId: String, favorite: Boolean) = serialized {
        val timestamp = if (favorite) now() else null
        if (timestamp == null) fallbackFavorites.remove(devotionalId) else fallbackFavorites[devotionalId] = timestamp
        try {
            store.setFavorite(devotionalId, timestamp)
            dirtyFavorites.remove(devotionalId)
            dbUnavailable = false
            flushDirty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            dirtyFavorites.add(devotionalId)
            dbUnavailable = true
        }
        updateFallbackFlag()
        publishFavorites()
    }

    override suspend fun setNote(devotionalId: String, text: String) = serialized {
        if (text.isEmpty()) {
            fallbackNotes.remove(devotionalId)
            noteState.value -= devotionalId
            // Always attempt durable deletes regardless of fallback latch so deleted notes never resurrect.
            try {
                store.setNote(devotionalId, null, now())
                dirtyNotes.remove(devotionalId)
                dbUnavailable = false
                flushDirty()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                dirtyNotes.add(devotionalId)
                dbUnavailable = true
            }
            updateFallbackFlag()
            return@serialized
        }
        fallbackNotes[devotionalId] = text
        noteState.value += devotionalId
        val payload = try {
            val encrypted = cipher.encrypt(text, devotionalId)
            cipherUnavailable = false
            encrypted
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            dirtyNotes.add(devotionalId)
            cipherUnavailable = true
            updateFallbackFlag()
            null
        }
        if (payload != null) {
            try {
                store.setNote(devotionalId, payload, now())
                dirtyNotes.remove(devotionalId)
                dbUnavailable = false
                flushDirty()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                dirtyNotes.add(devotionalId)
                dbUnavailable = true
            }
            updateFallbackFlag()
        }
    }

    override suspend fun clearAllPrivateData() = serialized {
        // Attempt durable store wipe, Keystore key deletion, and legacy cleanup independently.
        try {
            store.clear()
            dirtyFavorites.clear()
            dirtyNotes.clear()
            initialLoadFailed = false
            dbUnavailable = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            dbUnavailable = true
        }
        try {
            cipher.resetKey()
            cipherUnavailable = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            cipherUnavailable = true
        }
        trySafe { legacy?.clear() }
        fallbackFavorites.clear()
        fallbackNotes.clear()
        favoriteState.value = emptyList()
        noteState.value = emptySet()
        updateFallbackFlag()
    }
}

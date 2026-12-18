package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.data.content.BoundedLruCache
import com.example.dutifuldailydevotional.data.storage.EncryptedPayload
import com.example.dutifuldailydevotional.data.storage.LegacyData
import com.example.dutifuldailydevotional.data.storage.LocalUserDataRepository
import com.example.dutifuldailydevotional.data.storage.NoteCipher
import com.example.dutifuldailydevotional.data.storage.PrivateDataStore
import com.example.dutifuldailydevotional.model.AppPreferences
import com.example.dutifuldailydevotional.model.FavoriteRecord
import com.example.dutifuldailydevotional.model.ReadingFont
import com.example.dutifuldailydevotional.model.ReadingTextSize
import com.example.dutifuldailydevotional.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class UserDataAndCryptoTest {
    // Exercise real authenticated payloads on the JVM with a disposable test-only key.
    private class TestCipher : NoteCipher {
        private val key = SecretKeySpec(ByteArray(32), "AES")
        var resetCount = 0

        override fun encrypt(plaintext: String, associatedData: String): EncryptedPayload {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
            return EncryptedPayload(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), cipher.iv)
        }

        override fun decrypt(payload: EncryptedPayload, associatedData: String): String {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload.iv))
            if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
            return cipher.doFinal(payload.ciphertext).toString(Charsets.UTF_8)
        }

        override fun resetKey() {
            resetCount++
        }
    }

    private object BrokenNoteCipher : NoteCipher {
        override fun encrypt(plaintext: String, associatedData: String): EncryptedPayload =
            throw GeneralSecurityException()

        override fun decrypt(payload: EncryptedPayload, associatedData: String): String =
            throw GeneralSecurityException()
    }

    private class MemoryStore : PrivateDataStore {
        val favorites = mutableMapOf<String, Long>()
        val notes = mutableMapOf<String, EncryptedPayload>()
        var failed = false
        var migrated = false

        private fun checkAvailable() {
            if (failed) throw IOException()
        }

        override fun migrateOnce(importData: () -> Unit): Boolean {
            checkAvailable()
            if (migrated) return false
            val before = favorites.toMap()
            val originalNotes = notes.toMap()
            try {
                importData()
                migrated = true
                return true
            } finally {
                if (!migrated) {
                    favorites.clear()
                    favorites.putAll(before)
                    notes.clear()
                    notes.putAll(originalNotes)
                }
            }
        }

        override fun favorites(): List<FavoriteRecord> {
            checkAvailable()
            return favorites.map { FavoriteRecord(it.key, it.value) }
        }

        override fun notedIds(): Set<String> {
            checkAvailable()
            return notes.keys.toSet()
        }

        override fun note(id: String): EncryptedPayload? {
            checkAvailable()
            return notes[id]
        }

        override fun setFavorite(id: String, createdAt: Long?) {
            checkAvailable()
            if (createdAt == null) favorites.remove(id) else favorites[id] = createdAt
        }

        override fun setNote(id: String, payload: EncryptedPayload?, updatedAt: Long) {
            checkAvailable()
            if (payload == null) notes.remove(id) else notes[id] = payload
        }

        override fun clear() {
            checkAvailable()
            notes.clear()
            favorites.clear()
        }
    }

    private class Legacy(private val store: MemoryStore) : LegacyData {
        val entries = mutableMapOf("favorite:a" to 17L, "note:b" to "private")
        override fun read() = entries.toMap()
        override fun clear() {
            assertTrue("legacy erased before commit", store.migrated)
            entries.clear()
        }
    }

    private val store = MemoryStore()
    private val cipher = TestCipher()

    private fun repository(cipher: NoteCipher = this.cipher, legacy: LegacyData? = null): LocalUserDataRepository {
        var time = 100L
        return LocalUserDataRepository(store, cipher, Dispatchers.IO, legacy) { ++time }
    }

    @Test fun payloadEqualityIsByContentAndEachEncryptionUsesANewIv() {
        val a = cipher.encrypt("journal", "christian-1")
        val b = EncryptedPayload(a.ciphertext.copyOf(), a.iv.copyOf())
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, b.copy(iv = byteArrayOf(1)))
        assertNotEquals(a, b.copy(ciphertext = byteArrayOf(1)))
        assertFalse(a.iv.contentEquals(cipher.encrypt("journal", "christian-1").iv))
    }

    @Test fun associatedDataMismatchFailsDecryption() {
        val payload = cipher.encrypt("private note", "christian-1")
        assertEquals("private note", cipher.decrypt(payload, "christian-1"))
        try {
            cipher.decrypt(payload, "jewish-1")
            org.junit.Assert.fail("Expected AEAD failure for mismatched associatedData")
        } catch (_: GeneralSecurityException) {
            // Expected: ciphertext cannot be moved across devotional IDs.
        }
    }

    @Test fun notesSurviveReopenAndOnlyEmptyTextDeletes() = runTest {
        val repo = repository()
        repo.setNote("a", "שלום — مساء")
        repo.setNote("b", "  ")
        assertEquals(setOf("a", "b"), repo.notedIds.value)
        assertFalse(store.notes.getValue("a").ciphertext.contentEquals("שלום — مساء".toByteArray()))
        val reopened = repository()
        assertEquals("שלום — مساء", reopened.getNote("a"))
        assertEquals("  ", reopened.getNote("b"))
        reopened.setNote("a", "")
        assertEquals("", reopened.getNote("a"))
        assertEquals(setOf("b"), reopened.notedIds.value)
        assertFalse("a" in store.notes)
        assertFalse(reopened.isUsingInMemoryFallback.value)
    }

    @Test fun favoritesAreNewestFirstAndClearingIsDurable() = runTest {
        val repo = repository()
        repo.setFavorite("a", true)
        repo.setFavorite("b", true)
        assertEquals(listOf(FavoriteRecord("b", 102), FavoriteRecord("a", 101)), repo.favorites.value)
        repo.setFavorite("b", false)
        assertEquals(listOf(FavoriteRecord("a", 101)), repo.favorites.value)
        repo.setNote("a", "saved")
        repo.clearAllPrivateData()
        assertTrue(repo.favorites.value.isEmpty())
        assertTrue(repo.notedIds.value.isEmpty())
        assertEquals("", repo.getNote("a"))
        assertTrue(store.favorites.isEmpty() && store.notes.isEmpty())
        assertEquals(1, cipher.resetCount)
    }

    @Test fun migrationClearsOnlyAfterCommitAndNeverReplaysStaleData() = runTest {
        val legacy = Legacy(store)
        val repo = repository(legacy = legacy)
        assertEquals("private", repo.getNote("b"))
        assertEquals(listOf(FavoriteRecord("a", 17)), repo.favorites.value)
        assertTrue(legacy.entries.isEmpty())
        repo.setFavorite("a", false)
        repo.setNote("b", "newer")
        val replay = Legacy(store)
        val reopened = repository(legacy = replay)
        assertEquals("newer", reopened.getNote("b"))
        assertTrue(reopened.favorites.value.isEmpty())
        assertTrue(replay.entries.isEmpty())
    }

    @Test fun migrationFailureRollsBackAndKeepsLegacyForRetry() = runTest {
        val legacy = Legacy(store)
        val repo = repository(BrokenNoteCipher, legacy)
        assertEquals("private", repo.getNote("b"))
        assertEquals(listOf(FavoriteRecord("a", 17)), repo.favorites.value)
        assertTrue(repo.isUsingInMemoryFallback.value)
        assertTrue(store.favorites.isEmpty() && store.notes.isEmpty())
        assertEquals(2, legacy.entries.size)
        val recovered = repository(legacy = legacy)
        assertEquals("private", recovered.getNote("b"))
        assertFalse(recovered.isUsingInMemoryFallback.value)
        assertTrue(legacy.entries.isEmpty())
    }

    @Test fun staleLegacyValuesStayHiddenEvenWhenCleanupFails() = runTest {
        store.migrated = true
        store.notes["b"] = cipher.encrypt("latest", "b")
        val legacy = object : LegacyData {
            override fun read() = mapOf("favorite:a" to 17L, "note:b" to "obsolete")
            override fun clear() = throw IOException()
        }
        val repo = repository(legacy = legacy)
        assertEquals("latest", repo.getNote("b"))
        assertTrue(repo.favorites.value.isEmpty())
        assertFalse(repo.isUsingInMemoryFallback.value)
        repo.setFavorite("c", true)
        repo.setNote("c", "persisted")
        assertTrue("c" in store.favorites && "c" in store.notes)
    }

    @Test fun encryptionFailurePreservesFavoritesAndAllowsSessionOnlyEdits() = runTest {
        val repo = repository(BrokenNoteCipher)
        repo.setFavorite("a", true)
        assertFalse(repo.isUsingInMemoryFallback.value)
        repo.setNote("a", "session")
        assertTrue(repo.isUsingInMemoryFallback.value)
        assertTrue(store.notes.isEmpty())
        assertEquals("session", repo.getNote("a"))
        repo.setFavorite("b", true)
        assertEquals(listOf("b", "a"), repo.favorites.value.map { it.devotionalId })
        assertTrue("b" in store.favorites)
        repo.setFavorite("a", false)
        repo.setNote("a", "")
        assertFalse("a" in store.favorites)
        assertTrue(repo.notedIds.value.isEmpty())
        assertEquals("", repo.getNote("a"))
        repo.clearAllPrivateData()
        assertTrue(repo.favorites.value.isEmpty() && store.favorites.isEmpty())
    }

    @Test fun durableDeletesReachDatabaseEvenAfterFallbackLatch() = runTest {
        store.favorites["a"] = 10L
        store.notes["a"] = cipher.encrypt("secret", "a")
        val repo = repository(BrokenNoteCipher)
        repo.setNote("a", "edited")
        assertTrue(repo.isUsingInMemoryFallback.value)
        repo.setFavorite("a", false)
        repo.setNote("a", "")
        assertFalse("a" in store.favorites)
        assertFalse("a" in store.notes)
    }

    @Test fun corruptedNoteDoesNotHideOtherRowsOrLeakUnauthenticatedText() = runTest {
        store.notes["bad"] = cipher.encrypt("damaged", "bad").apply { ciphertext[0] = ciphertext[0].inc() }
        store.notes["good"] = cipher.encrypt("untouched", "good")
        val repo = repository()
        assertEquals("", repo.getNote("bad"))
        assertFalse(repo.isUsingInMemoryFallback.value)
        assertEquals("untouched", repo.getNote("good"))
        repo.setNote("bad", "replacement")
        assertEquals("replacement", repo.getNote("bad"))
        assertEquals("replacement", cipher.decrypt(store.notes.getValue("bad"), "bad"))
    }

    @Test fun transientOutageRetainsDirtyWarningUntilFlushedOnRecovery() = runTest {
        var failEncrypt = true
        val flakyCipher = object : NoteCipher {
            override fun encrypt(plaintext: String, associatedData: String): EncryptedPayload {
                if (failEncrypt) throw GeneralSecurityException()
                return cipher.encrypt(plaintext, associatedData)
            }

            override fun decrypt(payload: EncryptedPayload, associatedData: String) =
                cipher.decrypt(payload, associatedData)
        }
        val repo = repository(flakyCipher)
        repo.setNote("a", "unsaved note")
        assertTrue(repo.isUsingInMemoryFallback.value)
        assertFalse("a" in store.notes)

        // Recover cipher and write a different entry: dirty note "a" must flush and clear the fallback banner.
        failEncrypt = false
        repo.setNote("b", "second note")
        assertFalse(repo.isUsingInMemoryFallback.value)
        assertEquals("unsaved note", cipher.decrypt(store.notes.getValue("a"), "a"))
        assertEquals("second note", cipher.decrypt(store.notes.getValue("b"), "b"))
    }

    @Test fun clearAllPrivateDataAfterOutageClearsFallbackFlag() = runTest {
        store.failed = true
        val repo = repository()
        repo.setFavorite("a", true)
        assertTrue(repo.isUsingInMemoryFallback.value)
        store.failed = false
        repo.clearAllPrivateData()
        assertFalse(repo.isUsingInMemoryFallback.value)
        assertTrue(store.favorites.isEmpty() && store.notes.isEmpty())
    }

    @Test fun databaseFailureAfterLoadPreservesReadNotesAndReactiveState() = runTest {
        store.notes["a"] = cipher.encrypt("first", "a")
        val repo = repository()
        assertEquals("first", repo.getNote("a"))
        repo.setFavorite("a", true)
        store.failed = true
        repo.setNote("b", "second")
        assertTrue(repo.isUsingInMemoryFallback.value)
        assertEquals("first", repo.getNote("a"))
        assertEquals("second", repo.getNote("b"))
        assertEquals(setOf("a", "b"), repo.notedIds.value)
        assertEquals("a", repo.favorites.value.single().devotionalId)
        repo.clearAllPrivateData()
        assertTrue(repo.notedIds.value.isEmpty() && repo.favorites.value.isEmpty())
        assertEquals("", repo.getNote("a"))
    }

    @Test fun unavailableDatabaseStillAllowsConcurrentEdits() = runTest {
        store.failed = true
        val repo = repository()
        repo.awaitLoaded()
        assertTrue(repo.isUsingInMemoryFallback.value)
        exerciseConcurrentWrites(repo)
    }

    @Test fun serializedWritesKeepFlowsAndStorageInSync() = runTest {
        val repo = repository()
        exerciseConcurrentWrites(repo)
        assertFalse(repo.isUsingInMemoryFallback.value)
        assertEquals(store.notes.keys, repo.notedIds.value)
        assertEquals(store.favorites.keys, repo.favorites.value.map { it.devotionalId }.toSet())
    }

    private suspend fun exerciseConcurrentWrites(repo: LocalUserDataRepository) = kotlinx.coroutines.coroutineScope {
        val ids = List(64) { "id-$it" }
        ids.map { id ->
            async(Dispatchers.Default) {
                repo.setNote(id, id)
                repo.setFavorite(id, true)
            }
        }.awaitAll()
        assertEquals(ids.toSet(), repo.notedIds.value)
        assertEquals(ids.toSet(), repo.favorites.value.map { it.devotionalId }.toSet())
        ids.forEach { assertEquals(it, repo.getNote(it)) }
    }

    @Test fun lruPromotesHitsEvictsOldestAndRetriesNull() {
        val cache = BoundedLruCache<String, Int>(2)
        assertEquals(null, cache.getOrLoad("a") { null })
        assertEquals(1, cache.getOrLoad("a") { 1 })
        cache.getOrLoad("b") { 2 }
        assertEquals(1, cache.getOrLoad("a") { error("lost a") })
        cache.getOrLoad("c") { 3 }
        assertEquals(1, cache.getOrLoad("a") { error("evicted recent a") })
        assertEquals(4, cache.getOrLoad("b") { 4 })
    }

    @Test fun lruConcurrentMissLoadsOnce() = runTest {
        val cache = BoundedLruCache<String, Int>(16)
        val loads = AtomicInteger()
        val values = List(100) { async(Dispatchers.Default) { cache.getOrLoad("shared") { loads.incrementAndGet() } } }
        assertEquals(List(100) { 1 }, values.awaitAll())
        assertEquals(1, loads.get())
    }

    @Test fun preferenceKeysRoundTripAndUnknownKeysUseDefaults() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromKey(it.key)) }
        ReadingFont.entries.forEach { assertEquals(it, ReadingFont.fromKey(it.key)) }
        ReadingTextSize.entries.forEach { assertEquals(it, ReadingTextSize.fromKey(it.key)) }
        val defaults = AppPreferences()
        assertEquals(defaults.themeMode, ThemeMode.fromKey(null))
        assertEquals(defaults.readingFont, ReadingFont.fromKey("unknown"))
        assertEquals(defaults.readingTextSize, ReadingTextSize.fromKey(""))
        assertTrue(defaults.discreetWidget && defaults.useDynamicColor)
        assertFalse(defaults.screenPrivacyEnabled)
    }
}

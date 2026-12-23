package com.example.dutifuldailydevotional

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserDataTest {
    private val settings = InMemorySharedPreferences()
    private val data = InMemorySharedPreferences()
    private val userData = UserData(settings = settings, data = data)

    @Test
    fun freshDefaultsAreEmptyAndWalkthroughUnseen() {
        assertNull(userData.tradition)
        assertFalse(userData.hasSeenOrientation)
        assertTrue(userData.favorites().isEmpty())
        assertEquals("", userData.note("christian-1"))
    }

    @Test
    fun traditionPersistsAndUnknownValueReadsAsNull() {
        userData.tradition = Tradition.MUSLIM
        assertEquals(Tradition.MUSLIM, userData.tradition)
        settings.edit().putString("selectedTradition", "unknown").apply()
        assertNull(userData.tradition)
    }

    @Test
    fun orientationShowsOnceAndSupportsReplay() {
        assertFalse(userData.hasSeenOrientation)
        userData.hasSeenOrientation = true
        assertTrue(userData.hasSeenOrientation)
        userData.hasSeenOrientation = false
        assertFalse(userData.hasSeenOrientation)
    }

    @Test
    fun favoritesAddRemoveAndOrderNewestFirst() {
        data.edit()
            .putLong("favorite:christian-1", 100L)
            .putLong("favorite:jewish-2", 300L)
            .putLong("favorite:humanist-3", 200L)
            .apply()
        assertEquals(listOf("jewish-2", "humanist-3", "christian-1"), userData.favorites())
        assertTrue(userData.isFavorite("jewish-2"))

        userData.setFavorite("jewish-2", false)
        assertFalse(userData.isFavorite("jewish-2"))
        assertEquals(listOf("humanist-3", "christian-1"), userData.favorites())
    }

    @Test
    fun notesPersistAndClearingRemovesStoredKey() {
        userData.setNote("christian-1", "Keep steady.")
        assertEquals("Keep steady.", userData.note("christian-1"))
        assertTrue(data.contains("note:christian-1"))

        userData.setNote("christian-1", "")
        assertEquals("", userData.note("christian-1"))
        assertFalse(data.contains("note:christian-1"))
    }

    @Test
    fun favoritesAndNotesStayIsolatedFromSettingsStore() {
        userData.tradition = Tradition.CHRISTIAN
        userData.setFavorite("christian-1", true)
        userData.setNote("christian-1", "Private reflection")
        assertTrue(settings.all.keys.all { !it.startsWith("favorite:") && !it.startsWith("note:") })
    }
}

private class InMemorySharedPreferences : SharedPreferences {
    private val map = linkedMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(map)
    override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        @Suppress("UNCHECKED_CAST") (map[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) =
            apply { if (key != null) pending[key] = values?.toSet() }
        override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
        override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
        override fun clear() = apply { clearAll = true }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            if (clearAll) map.clear()
            for ((k, v) in pending) {
                if (v == null) map.remove(k) else map[k] = v
            }
        }
    }
}

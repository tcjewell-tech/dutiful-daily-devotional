package com.example.dutifuldailydevotional.data.content

internal class BoundedLruCache<K, V : Any>(private val maxSize: Int) {
    init {
        require(maxSize > 0)
    }

    private val entries = object : LinkedHashMap<K, V>(maxSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>): Boolean = size > maxSize
    }

    @Synchronized
    fun getOrLoad(key: K, load: () -> V?): V? =
        entries[key] ?: load()?.also { entries[key] = it }
}

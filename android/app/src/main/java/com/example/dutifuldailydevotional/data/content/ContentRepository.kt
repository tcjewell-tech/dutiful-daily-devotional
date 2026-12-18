package com.example.dutifuldailydevotional.data.content

import android.content.Context
import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.Tradition
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate

interface ContentRepository {
    suspend fun loadDevotionals(tradition: Tradition): List<Devotional>
    suspend fun loadToday(tradition: Tradition, date: LocalDate = LocalDate.now()): Devotional?
    suspend fun loadById(id: String): Devotional?
    suspend fun loadByIds(ids: List<String>): List<Devotional> = ids.mapNotNull { loadById(it) }
    suspend fun loadDivision(devotional: Devotional): Pair<SourceReference, TextDivision>?
    fun devotionalsSync(tradition: Tradition): List<Devotional>
    fun todaySync(tradition: Tradition, date: LocalDate = LocalDate.now()): Devotional?
    fun byIdSync(id: String): Devotional?
}

class AssetContentRepository internal constructor(
    private val openAsset: (String) -> InputStream,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val parseDivision: (InputStream, Int) -> TextDivision? = LocalTextParser::divisionFromStream,
) : ContentRepository {
    constructor(context: Context, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) :
        this(context.applicationContext.assets::open, ioDispatcher)

    private data class CachedCatalog(val ordered: List<Devotional>, val byDay: Map<Int, Devotional>)

    private val catalogs = mutableMapOf<Tradition, CachedCatalog>()
    private val divisions = BoundedLruCache<String, TextDivision>(maxSize = 16)

    private fun catalog(tradition: Tradition): CachedCatalog? = synchronized(catalogs) {
        catalogs[tradition]?.let { return it }
        val json = readAsset("Devotionals/${tradition.key}.json") {
            it.bufferedReader(Charsets.UTF_8).readText()
        } ?: return null
        val entries = DevotionalParser.parse(json, tradition)
        if (entries.isEmpty()) return null
        CachedCatalog(entries, entries.associateBy { it.day }).also { catalogs[tradition] = it }
    }

    private fun <T> readAsset(path: String, read: (InputStream) -> T): T? = try {
        openAsset(path).use(read)
    } catch (_: IOException) {
        null
    }

    override fun devotionalsSync(tradition: Tradition) = catalog(tradition)?.ordered.orEmpty()

    override fun todaySync(tradition: Tradition, date: LocalDate) =
        DevotionalProvider.devotional(devotionalsSync(tradition), date)

    override fun byIdSync(id: String): Devotional? {
        val parts = id.split('-')
        if (parts.size != 2) return null
        val tradition = Tradition.fromKey(parts[0]) ?: return null
        val day = parts[1].toIntOrNull()?.takeIf { it > 0 && parts[1] == it.toString() } ?: return null
        return catalog(tradition)?.byDay?.get(day)
    }

    override suspend fun loadDevotionals(tradition: Tradition) =
        withContext(ioDispatcher) { devotionalsSync(tradition) }

    override suspend fun loadToday(tradition: Tradition, date: LocalDate) =
        withContext(ioDispatcher) { todaySync(tradition, date) }

    override suspend fun loadById(id: String) = withContext(ioDispatcher) { byIdSync(id) }

    override suspend fun loadByIds(ids: List<String>): List<Devotional> =
        if (ids.isEmpty()) emptyList() else withContext(ioDispatcher) { ids.mapNotNull(::byIdSync) }

    override suspend fun loadDivision(devotional: Devotional) = withContext(ioDispatcher) {
        val tradition = devotional.tradition
        val reference = SourceReference.parse(devotional.reference, tradition) ?: return@withContext null
        val key = "${tradition.key}/${reference.work}#${reference.division}"
        divisions.getOrLoad(key) {
            readAsset("${tradition.textDirectory}/${reference.work}.json") {
                parseDivision(it, reference.division)?.takeIf { division -> division.verses.isNotEmpty() }
            }
        }?.let { reference to it }
    }
}

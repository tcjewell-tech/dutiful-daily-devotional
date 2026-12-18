package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.data.content.AssetContentRepository
import com.example.dutifuldailydevotional.data.content.DevotionalParser
import com.example.dutifuldailydevotional.data.content.LocalTextParser
import com.example.dutifuldailydevotional.model.Tradition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

class DevotionalRepositoryTest {
    private val catalog = File("../../Shared/Resources/Devotionals/christian.json")

    @Test fun missingMalformedAndEmptyCatalogsRetryUntilSuccessful() = runTest {
        var attempts = 0
        val repo = AssetContentRepository(openAsset = { path ->
            assertEquals("Devotionals/christian.json", path)
            when (++attempts) {
                1 -> throw IOException()
                2 -> "{bad".byteInputStream()
                3 -> """{"tradition":"christian","entries":[]}""".byteInputStream()
                else -> catalog.inputStream()
            }
        })
        repeat(3) { assertTrue(repo.loadDevotionals(Tradition.CHRISTIAN).isEmpty()) }
        val entries = repo.loadDevotionals(Tradition.CHRISTIAN)
        assertEquals(270, entries.size)
        assertSame(entries, repo.devotionalsSync(Tradition.CHRISTIAN))
        assertSame(entries.first(), repo.loadToday(Tradition.CHRISTIAN, LocalDate.of(2028, 1, 1)))
        for (entry in entries) assertSame(entry, repo.byIdSync(entry.id))
        assertNull(repo.loadById("christian-271"))
        assertNull(repo.byIdSync("christian-01"))
        assertNull(repo.byIdSync("christian-+1"))
        assertNull(repo.byIdSync("christian-1-extra"))
        assertEquals(4, attempts)
    }

    @Test fun concurrentLoadsShareOneCatalogPerTradition() = runTest {
        val opens = AtomicInteger()
        val repo = AssetContentRepository(openAsset = {
            opens.incrementAndGet()
            File("../../Shared/Resources", it).inputStream()
        })
        val readings = List(32) { i ->
            async(Dispatchers.Default) { repo.loadById("${Tradition.entries[i % 4].key}-270") }
        }.awaitAll()
        assertEquals(4, opens.get())
        assertEquals(Tradition.entries.toSet(), readings.map { it!!.tradition }.toSet())
    }

    @Test fun sparseDayNumbersAreIndexedByDayAndSorted() {
        val json = org.json.JSONObject(catalog.readText())
        val all = json.getJSONArray("entries")
        json.put("entries", org.json.JSONArray().put(all[269]).put(all[3]))
        val repo = AssetContentRepository(openAsset = { json.toString().byteInputStream() })
        val ordered = repo.devotionalsSync(Tradition.CHRISTIAN)
        assertEquals(listOf(4, 270), ordered.map { it.day })
        assertSame(ordered.last(), repo.byIdSync("christian-270"))
        assertNull(repo.byIdSync("christian-1"))
    }

    @Test fun divisionRetriesAndCachesByWorkAndChapterAcrossReferences() = runTest {
        var reads = 0
        val repo = AssetContentRepository(
            openAsset = { path ->
                if (++reads == 1) throw IOException()
                if (reads == 2) "{".byteInputStream()
                else File("../../DutifulDailyDevotional/Resources/Texts", path).inputStream()
            },
            parseDivision = { stream, number ->
                LocalTextParser.division(stream.bufferedReader(Charsets.UTF_8).readText(), number)
            },
        )
        val entry = DevotionalParser.parse(catalog.readText(), Tradition.CHRISTIAN).first()
        val john = entry.copy(reference = "John 14:27")
        assertNull(repo.loadDivision(john))
        assertNull(repo.loadDivision(john))
        val chapter = repo.loadDivision(john)!!.second
        val adjacent = repo.loadDivision(entry.copy(reference = "John 14:28"))!!
        assertSame(chapter, adjacent.second)
        assertEquals(28..28, adjacent.first.verses)
        assertEquals(3, reads)
        assertEquals(15, repo.loadDivision(entry.copy(reference = "John 15:1"))!!.second.number)
        assertEquals(4, reads)
    }
}

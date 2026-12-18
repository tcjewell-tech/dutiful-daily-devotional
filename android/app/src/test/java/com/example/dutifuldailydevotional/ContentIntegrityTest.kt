package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.data.content.DevotionalParser
import com.example.dutifuldailydevotional.data.content.LocalTextParser
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.Tradition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ContentIntegrityTest {
    private val texts = File("../../DutifulDailyDevotional/Resources/Texts")
    private val whitespace = Regex("""[\s\p{Z}]+""")
    private fun normalize(text: String) = text.trim().replace(whitespace, " ")

    @Test fun everyPassageMatchesItsBundledSource() {
        var count = 0
        for (tradition in Tradition.entries) {
            val catalog = File("../../Shared/Resources/Devotionals/${tradition.key}.json")
            val entries = DevotionalParser.parse(catalog.readText(Charsets.UTF_8), tradition)
            assertEquals(tradition.key, 270, entries.size)
            val references = entries.map { it to checkNotNull(SourceReference.parse(it.reference, tradition)) { it.id } }
            for ((work, readings) in references.groupBy { it.second.work }) {
                val json = File(texts, "${tradition.textDirectory}/$work.json").readText(Charsets.UTF_8)
                val divisions = mutableMapOf<Int, TextDivision>()
                for ((devotional, ref) in readings) {
                    val label = "${devotional.id} ${devotional.reference}"
                    val division = divisions.getOrPut(ref.division) {
                        checkNotNull(LocalTextParser.division(json, ref.division)) { label }
                    }
                    val passage = checkNotNull(LocalTextParser.passageText(division, ref)) { label }
                    assertEquals(label, normalize(devotional.passageText), normalize(passage))
                    count++
                }
            }
        }
        assertEquals(1080, count)
    }

    @Test fun lastDivisionsInLargeWorksAreReadable() {
        for ((path, last) in listOf("stoics/Letters.json" to 124, "web/Psalms.json" to 150)) {
            val json = File(texts, path).readText(Charsets.UTF_8)
            val division = checkNotNull(LocalTextParser.division(json, last))
            assertEquals(last, division.number)
            assertTrue(division.verses.last().text.isNotBlank())
        }
    }
}

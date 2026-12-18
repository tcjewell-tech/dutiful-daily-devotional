package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.data.content.AssetContentRepository
import com.example.dutifuldailydevotional.data.content.DevotionalParser
import com.example.dutifuldailydevotional.data.content.DevotionalProvider
import com.example.dutifuldailydevotional.data.content.LocalTextParser
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.TextVerse
import com.example.dutifuldailydevotional.model.Tradition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Mirrors the iOS DevotionalProvider, SourceReference, content and LocalTextStore tests. */
class ContentTest {
    // Unit tests run with the module directory (android/app) as the working directory.
    private val repoRoot = File("../..")

    private fun entries(t: Tradition) =
        DevotionalParser.parse(File(repoRoot, "Shared/Resources/Devotionals/${t.key}.json").readText(), t)

    private fun index(y: Int, m: Int, d: Int) = DevotionalProvider.index(LocalDate.of(y, m, d).dayOfYear, 90)

    @Test fun dayIndexMatchesSpec() {
        assertEquals(0, index(2027, 1, 1))
        assertEquals(364 % 90, index(2026, 12, 31))
        assertEquals(365 % 90, index(2028, 12, 31))
        assertEquals(59, index(2028, 2, 29))
        assertEquals(0, DevotionalProvider.index(5, 0))
        assertEquals(0, DevotionalProvider.index(0, 90))
    }

    /** Same fixture the iOS DevotionalProviderTests read, so both platforms pick the same entry. */
    @Test fun sharedDaySelectionFixture() {
        val cases = JSONObject(File(repoRoot, "Shared/TestFixtures/day_selection_cases.json").readText()).getJSONArray("cases")
        assertTrue(cases.length() > 0)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val date = LocalDate.parse(c.getString("date"))
            assertEquals("${c.getString("date")} with ${c.getInt("count")} entries",
                c.getInt("index"), DevotionalProvider.index(date.dayOfYear, c.getInt("count")))
        }
    }

    @Test fun archiveDatesRunFromJanuaryFirstThroughToday() {
        val dates = DevotionalProvider.datesThisYear(LocalDate.of(2028, 3, 1))
        assertEquals(61, dates.size)
        assertEquals(LocalDate.of(2028, 1, 1), dates.first())
        assertEquals(LocalDate.of(2028, 3, 1), dates.last())
    }

    @Test fun nextMidnightFollowsLocalCalendarAcrossDstAndYearEnd() {
        val zone = ZoneId.of("America/New_York")
        for ((date, hours) in listOf("2026-03-08" to 23, "2026-11-01" to 25, "2026-12-31" to 24)) {
            val start = LocalDate.parse(date).atStartOfDay(zone)
            val expected = start.toInstant().toEpochMilli() + hours * 3_600_000L
            assertEquals(expected, DevotionalProvider.nextMidnightEpochMillis(start))
            assertEquals(expected, DevotionalProvider.nextMidnightEpochMillis(start.plusHours(12)))
        }
        val late = ZonedDateTime.parse("2028-02-29T23:59:59.999+05:30")
        assertEquals(late.toInstant().toEpochMilli() + 1, DevotionalProvider.nextMidnightEpochMillis(late))
    }

    @Test fun byIdRejectsExtraPartsBeforeOpeningAssets() {
        val repo = AssetContentRepository(openAsset = { error("unexpected asset read") })
        for (id in listOf("christian-1-extra", "christian-1-", "christian", "christian-", "unknown-1", "jewish-x")) {
            assertNull(id, repo.byIdSync(id))
        }
    }

    @Test fun missingAndDuplicateVersesCannotProduceAPartialPassage() {
        val ref = SourceReference("John", 14, 1..2)
        val verse = TextVerse(1, "One")
        assertNull(LocalTextParser.passageText(TextDivision(14, listOf(verse, verse)), ref))
        assertNull(LocalTextParser.passageText(TextDivision(14, emptyList()), ref.copy(verses = null)))
        assertNull(LocalTextParser.division("{", 1))
    }

    @Test fun everyTraditionDecodesWithContiguousDaysAndSharedThemes() {
        val christian = entries(Tradition.CHRISTIAN)
        assertFalse(christian.isEmpty())
        for (t in Tradition.entries) {
            val e = entries(t)
            assertEquals("$t days", (1..christian.size).toList(), e.map { it.day })
            assertEquals("$t themes", christian.map { it.theme }, e.map { it.theme })
            assertTrue(e.size <= 270)
            for (d in e) {
                assertEquals(d.id, 3, d.studyPrompts.size)
                assertTrue(d.id, (d.studyPrompts + listOf(d.theme, d.reference, d.passageText, d.reflection)).all { it.isNotBlank() })
                assertNotNull(d.id, SourceReference.parse(d.reference, t))
            }
        }
    }

    @Test fun wrongTraditionOrMalformedJsonGivesNoEntries() {
        val christianJson = File(repoRoot, "Shared/Resources/Devotionals/christian.json").readText()
        assertTrue(DevotionalParser.parse(christianJson, Tradition.JEWISH).isEmpty())
        assertTrue(DevotionalParser.parse("{not json", Tradition.CHRISTIAN).isEmpty())
    }

    @Test fun referencesParseLikeIos() {
        assertEquals(SourceReference("John", 14, 27..27), SourceReference.parse("John 14:27", Tradition.CHRISTIAN))
        assertEquals(SourceReference("1 John", 4, 19..19), SourceReference.parse("1 John 4:19", Tradition.CHRISTIAN))
        assertEquals(SourceReference("Philippians", 4, 6..7), SourceReference.parse("Philippians 4:6-7", Tradition.CHRISTIAN))
        assertEquals(SourceReference("94", 94, 5..6), SourceReference.parse("Qur'an 94:5-6", Tradition.MUSLIM))
        assertEquals(SourceReference("94", 94, 5..5), SourceReference.parse("Qur’an 94:5", Tradition.MUSLIM))
        assertEquals(SourceReference("Meditations", 4, 3..3), SourceReference.parse("Meditations 4.3", Tradition.HUMANIST))
        assertEquals(SourceReference("Enchiridion", 5, null), SourceReference.parse("Enchiridion 5", Tradition.HUMANIST))
        assertEquals(SourceReference("Letters", 13, 4..4), SourceReference.parse("Seneca, Letters 13.4", Tradition.HUMANIST))
        for (bad in listOf("", "John", "John 14", "John 14:9-3", "John 0:1")) {
            assertNull(bad, SourceReference.parse(bad, Tradition.CHRISTIAN))
        }
        assertNull(SourceReference.parse("Qur'an 115:1", Tradition.MUSLIM))
        assertNull(SourceReference.parse("Meditations 4:3", Tradition.HUMANIST))
        assertNull(SourceReference.parse("Enchiridion 0", Tradition.HUMANIST))
    }

    @Test fun fullTextLookupUsesSharedFixture() {
        val json = File(repoRoot, "DutifulDailyDevotionalTests/Fixtures/Texts/web/John.json").readText()
        val division = LocalTextParser.division(json, 14)!!
        assertEquals(listOf(26, 27, 28), division.verses.map { it.number })
        val text = LocalTextParser.passageText(division, SourceReference("John", 14, 27..28))!!
        assertTrue(text.startsWith("Peace I leave with you.") && text.endsWith("for the Father is greater than I."))
        assertNull(LocalTextParser.passageText(division, SourceReference("John", 14, 28..30)))
        assertNull(LocalTextParser.division(json, 15))
    }
}

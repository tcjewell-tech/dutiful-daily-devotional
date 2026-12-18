package com.example.dutifuldailydevotional

import androidx.test.platform.app.InstrumentationRegistry
import com.example.dutifuldailydevotional.data.content.LocalTextParser
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.TextVerse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTextStreamParserTest {
    private val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets

    private fun checkDivision(path: String, number: Int, count: Int, opening: String) {
        val division = assets.open(path).use { LocalTextParser.divisionFromStream(it, number) }
        checkNotNull(division) { "Missing division $number in $path" }
        assertEquals(number, division.number)
        assertEquals((1..count).toList(), division.verses.map { it.number })
        assertTrue(division.verses.first().text.startsWith(opening))
        assertTrue(division.verses.all { it.text.isNotBlank() })
    }

    @Test fun firstAndLastLetters() {
        checkDivision("stoics/Letters.json", 124, 24, "Full many an ancient precept")
        checkDivision("stoics/Letters.json", 1, 5, "Continue to act thus")
    }

    @Test fun sameLengthPsalmsHaveDistinctText() {
        checkDivision("web/Psalms.json", 150, 6, "Praise Yah!")
        checkDivision("web/Psalms.json", 23, 6, "A Psalm by David.")
    }

    @Test fun longDivisionsIncludeEveryVerse() {
        checkDivision("jps1917/Psalms.json", 119, 176, "ALEPH.")
        checkDivision("pickthall/2.json", 2, 286, "Alif. Lam. Mim.")
    }

    private fun parse(json: String) = LocalTextParser.divisionFromStream(json.byteInputStream(), 2)

    @Test fun reorderedFieldsAndUnknownNestedValues() {
        val json = """
            {"metadata":{"extra":[1,2]}, "divisions":[
              {"verses":[{"text":"skip","number":1}],"number":1},
              {"other":[{}],"verses":[{"text":"chosen","unknown":{"x":true},"number":7}],"number":2}
            ]}
        """.trimIndent()
        assertEquals(TextDivision(2, listOf(TextVerse(7, "chosen"))), parse(json))
    }

    @Test fun missingDivision() {
        assertNull(parse("""{"divisions":[{"number":1,"verses":[]}]}"""))
    }

    @Test fun truncatedVerseReturnsNoPartialDivision() {
        assertNull(parse("""{"divisions":[{"number":2,"verses":[{"number":1,"text":"unfinished"""))
    }

    @Test fun invalidJsonAndBadNumbers() {
        assertNull(parse("{invalid"))
        assertNull(parse("""{"divisions":[{"number":"bad","verses":[]}]}"""))
    }
}

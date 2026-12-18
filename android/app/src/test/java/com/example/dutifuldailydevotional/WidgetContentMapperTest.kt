package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.model.Tradition
import com.example.dutifuldailydevotional.widget.WidgetContent
import com.example.dutifuldailydevotional.widget.WidgetContentMapper
import com.example.dutifuldailydevotional.widget.WidgetLayoutKind
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetContentMapperTest {
    private val reading = Devotional(
        Tradition.CHRISTIAN, 1, "Peace", "John 14:27", "Private passage", "Reflection", listOf("Question"),
    )
    private val title = "Daily reflection"
    private val body = "Open the app to choose a tradition."

    private fun map(
        width: Int,
        height: Int = 110,
        discreet: Boolean = false,
        keyguard: Boolean = false,
        devotional: Devotional? = reading,
    ) = WidgetContentMapper.map(devotional, discreet, keyguard, width, height, title, body)

    @Test fun discreetShowsOnlyThemeOnBothHostsAtEverySize() {
        for (keyguard in listOf(false, true)) {
            for (width in listOf(0, 110, 219, 220, 530)) {
                assertEquals(
                    WidgetContent(WidgetLayoutKind.DISCREET, "Peace"),
                    map(width, height = 300, discreet = true, keyguard = keyguard),
                )
            }
        }
    }

    @Test fun compactOmitsPassageOnBothHosts() {
        val expected = WidgetContent(WidgetLayoutKind.SMALL, "Peace", reference = "John 14:27")
        assertEquals(expected, map(110))
        assertEquals(expected, map(219, keyguard = true))
        assertEquals(expected, map(530, height = 99))
    }

    @Test fun wideIncludesPassageAndReferenceWhenDiscreetIsOff() {
        val expected = WidgetContent(WidgetLayoutKind.MEDIUM, "Peace", "Private passage", "John 14:27")
        assertEquals(expected, map(220, height = 100))
        assertEquals(expected, map(530, height = 300, keyguard = true))
    }

    @Test fun unconfiguredUsesMultilineFieldForEntireNeutralPrompt() {
        for (discreet in listOf(false, true)) {
            assertEquals(
                WidgetContent(WidgetLayoutKind.DISCREET, body),
                map(110, discreet = discreet, devotional = null),
            )
            assertEquals(
                WidgetContent(WidgetLayoutKind.DISCREET, "$title\n$body"),
                map(220, discreet = discreet, keyguard = true, devotional = null),
            )
        }
    }
}

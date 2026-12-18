package com.example.dutifuldailydevotional

import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dutifuldailydevotional.data.content.AssetContentRepository
import com.example.dutifuldailydevotional.data.time.CurrentDateObserver
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.Tradition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.time.LocalDate
import java.time.ZoneId

class AppUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val content = AssetContentRepository(context)
    private val date = LocalDate.now()
    private val christian by lazy { checkNotNull(content.todaySync(Tradition.CHRISTIAN, date)) }

    // The activity rule launches before JUnit's @Before. Reset storage in an outer rule
    // so even the first ViewModel and its asynchronous database startup see empty storage.
    @get:Rule(order = 0)
    val cleanStorage = object : ExternalResource() {
        override fun before() {
            com.example.dutifuldailydevotional.ui.AppDependencies.resetForTesting()
            for (name in listOf("settings", "user_data")) {
                check(context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit())
            }
            val database = "user_data.db"
            if (context.getDatabasePath(database).exists()) check(context.deleteDatabase(database))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun await(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag)

    private fun click(tag: String) {
        await(hasTestTag(tag))
        node(tag).performClick()
    }

    private fun clickInSettings(tag: String) {
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
        }
        node(tag).performScrollTo().performClick()
    }

    private fun back() {
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    @Before fun chooseChristian() {
        click("onboarding_tradition_christian")
        await(hasTestTag("devotional_passage") and hasText(christian.passageText, substring = true))
    }

    @Test fun onboardingOpensTodaysChristianReading() {
        node("devotional_passage").assertIsDisplayed()
        await(hasTestTag("devotional_theme") and hasText(christian.theme, substring = true))
    }

    @Test fun changingTraditionReplacesTodaysPassage() {
        val jewish = checkNotNull(content.todaySync(Tradition.JEWISH, date))
        assertNotEquals(christian.passageText, jewish.passageText)
        click("nav_settings")
        clickInSettings("settings_tradition_jewish")
        click("nav_today")
        await(hasTestTag("devotional_passage") and hasText(jewish.passageText, substring = true))
        node("devotional_passage").assertIsDisplayed()
    }

    @Test fun removingReadingFromFavoriteDetailEmptiesList() {
        click("favorite_button")
        click("nav_favorites")
        val row = "favorite_row_${christian.id}"
        click(row)
        click("favorite_button")
        back()
        await(hasTestTag("favorites_empty"))
        node("favorites_empty").assertIsDisplayed()
        node(row).assertDoesNotExist()
    }

    @Test fun studyHighlightsTodaysVerseAndRestoresPrivateNote() {
        val reference = checkNotNull(SourceReference.parse(christian.reference, christian.tradition))
        val highlighted = "study_verse_highlighted_${checkNotNull(reference.verses).first}"
        click("study_button")
        await(hasTestTag("study_list"))
        val list = node("study_list").assertIsDisplayed()
        list.performScrollToNode(hasTestTag(highlighted))
        node(highlighted).assertIsDisplayed()
        node("study_fallback_banner").assertDoesNotExist()

        val note = "Remember this reading."
        val input = hasTestTag("study_note_input")
        list.performScrollToNode(input)
        node("study_note_input").performTextInput(note)
        await(input and hasText(note))
        back()
        click("study_button")
        await(hasTestTag("study_list"))
        node("study_list").performScrollToNode(input)
        await(input and hasText(note))
    }

    @Test fun archiveSearchExcludesThenRestoresTodaysRow() {
        click("nav_archive")
        val row = "archive_row_$date"
        await(hasTestTag(row))
        node("archive_search").performTextInput("unmatchedXYZ999")
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag(row).fetchSemanticsNodes().isEmpty()
        }
        node("archive_search").performTextReplacement(christian.reference)
        await(hasTestTag(row))
        node(row).assertIsDisplayed()
    }

    @Test fun settingsOpensSupportAndSources() {
        click("nav_settings")
        await(hasTestTag("settings_tradition_christian"))
        clickInSettings("settings_need_to_talk")
        await(hasText(context.getString(R.string.talk_intro)))
        back()
        clickInSettings("settings_about")
        await(hasText(context.getString(R.string.about_privacy_body)))
    }
}

// Uses real receiver registration, which the local JVM's android.jar stubs cannot provide.
class CurrentDateObserverTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    @Test fun activeObserverAdvancesAtLocalMidnight() = runBlocking(Dispatchers.Main.immediate) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val midnight = LocalDate.of(2026, 3, 9).atStartOfDay(ZoneId.of("America/Los_Angeles"))
        var now = midnight.minusNanos(100_000_000)
        val observer = CurrentDateObserver(context, clock = { now.toLocalDate() }, nowMillis = { now })
        val owner = Owner()
        owner.lifecycle.addObserver(observer)
        try {
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            assertEquals(LocalDate.of(2026, 3, 8), observer.currentDate.value)
            now = midnight
            val next = withTimeout(5_000) { observer.currentDate.first { it == midnight.toLocalDate() } }
            assertEquals(LocalDate.of(2026, 3, 9), next)
        } finally {
            owner.lifecycle.currentState = Lifecycle.State.DESTROYED
        }
    }

    @Test fun resumeAndRestartRefreshTheDateWithoutWaitingForMidnight() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            var today = LocalDate.of(2028, 2, 28)
            val observer = CurrentDateObserver(instrumentation.targetContext, clock = { today })
            val owner = Owner()
            owner.lifecycle.addObserver(observer)
            try {
                owner.lifecycle.currentState = Lifecycle.State.STARTED
                assertEquals(today, observer.currentDate.value)
                today = today.plusDays(1)
                owner.lifecycle.currentState = Lifecycle.State.RESUMED
                assertEquals(today, observer.currentDate.value)
                owner.lifecycle.currentState = Lifecycle.State.CREATED
                today = today.plusDays(1)
                owner.lifecycle.currentState = Lifecycle.State.STARTED
                assertEquals(today, observer.currentDate.value)
            } finally {
                owner.lifecycle.currentState = Lifecycle.State.DESTROYED
            }
        }
    }
}

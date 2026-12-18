package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.data.content.ContentRepository
import com.example.dutifuldailydevotional.data.content.DevotionalProvider
import com.example.dutifuldailydevotional.data.storage.PreferencesRepository
import com.example.dutifuldailydevotional.data.storage.UserDataRepository
import com.example.dutifuldailydevotional.model.AppPreferences
import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.model.FavoriteRecord
import com.example.dutifuldailydevotional.model.ReadingFont
import com.example.dutifuldailydevotional.model.ReadingTextSize
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.ThemeMode
import com.example.dutifuldailydevotional.model.Tradition
import com.example.dutifuldailydevotional.ui.AppViewModel
import com.example.dutifuldailydevotional.ui.navigation.Route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

private class FakePreferences : PreferencesRepository {
    private val state = MutableStateFlow(AppPreferences())
    override val preferences = state
    override fun currentPreferences() = state.value
    override fun setTradition(tradition: Tradition?) = state.update { it.copy(selectedTradition = tradition) }
    override fun setDiscreetWidget(enabled: Boolean) = state.update { it.copy(discreetWidget = enabled) }
    override fun setThemeMode(mode: ThemeMode) = state.update { it.copy(themeMode = mode) }
    override fun setUseDynamicColor(enabled: Boolean) = state.update { it.copy(useDynamicColor = enabled) }
    override fun setReadingFont(font: ReadingFont) = state.update { it.copy(readingFont = font) }
    override fun setReadingTextSize(size: ReadingTextSize) = state.update { it.copy(readingTextSize = size) }
    override fun setScreenPrivacyEnabled(enabled: Boolean) = state.update { it.copy(screenPrivacyEnabled = enabled) }
}

private class FakeUserData : UserDataRepository {
    override val favorites = MutableStateFlow<List<FavoriteRecord>>(emptyList())
    override val notedIds = MutableStateFlow<Set<String>>(emptySet())
    override val isUsingInMemoryFallback = MutableStateFlow(false)
    val notes = mutableMapOf<String, String>()
    val noteWrites = mutableListOf<Pair<String, String>>()
    private var clock = 0L

    override suspend fun getNote(devotionalId: String) = notes[devotionalId].orEmpty()

    override suspend fun setFavorite(devotionalId: String, favorite: Boolean) = favorites.update { saved ->
        val others = saved.filterNot { it.devotionalId == devotionalId }
        if (favorite) listOf(FavoriteRecord(devotionalId, ++clock)) + others else others
    }

    override suspend fun setNote(devotionalId: String, text: String) {
        noteWrites += devotionalId to text
        if (text.isEmpty()) notes.remove(devotionalId) else notes[devotionalId] = text
        notedIds.value = notes.keys.toSet()
    }

    override suspend fun clearAllPrivateData() {
        notes.clear()
        favorites.value = emptyList()
        notedIds.value = emptySet()
    }
}

private class FakeContent : ContentRepository {
    private val catalogs = Tradition.entries.associateWith { tradition ->
        (1..366).map { day ->
            Devotional(tradition, day, "${tradition.key} theme $day", "Ref $day", "Passage $day", "Reflection", emptyList())
        }
    }

    override fun devotionalsSync(tradition: Tradition) = catalogs.getValue(tradition)
    override fun todaySync(tradition: Tradition, date: LocalDate) =
        DevotionalProvider.devotional(devotionalsSync(tradition), date)

    override fun byIdSync(id: String) = catalogs.values.flatten().firstOrNull { it.id == id }
    override suspend fun loadDevotionals(tradition: Tradition) = devotionalsSync(tradition)
    override suspend fun loadToday(tradition: Tradition, date: LocalDate) = todaySync(tradition, date)
    override suspend fun loadById(id: String) = byIdSync(id)
    override suspend fun loadDivision(devotional: Devotional): Pair<SourceReference, TextDivision>? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    // Also stands in for Dispatchers.Main, so viewModelScope runs eagerly on the test's virtual clock.
    private val dispatcher = UnconfinedTestDispatcher()
    private val preferences = FakePreferences()
    private val userData = FakeUserData()
    private val content = FakeContent()
    private val date = MutableStateFlow(LocalDate.of(2026, 12, 31))
    private var widgetRefreshes = 0
    private val noteId = "christian-1"

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = AppViewModel(preferences, userData, content, date) { widgetRefreshes++ }

    @Test
    fun selectingATraditionLoadsTodayAndTheArchiveAndRefreshesTheWidget() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertNull(viewModel.todayDevotional.value)
        assertFalse(viewModel.isLoadingToday.value)
        assertTrue(viewModel.archiveCatalog.value.isEmpty())

        viewModel.selectTradition(Tradition.CHRISTIAN)
        assertEquals(content.todaySync(Tradition.CHRISTIAN, date.value), viewModel.todayDevotional.value)
        assertEquals(content.devotionalsSync(Tradition.CHRISTIAN), viewModel.archiveCatalog.value)
        assertEquals(1, widgetRefreshes)

        viewModel.selectTradition(Tradition.CHRISTIAN)
        assertEquals("choosing the same tradition again changes nothing", 1, widgetRefreshes)

        viewModel.selectTradition(Tradition.MUSLIM)
        assertEquals(Tradition.MUSLIM, viewModel.todayDevotional.value?.tradition)
        assertEquals(content.devotionalsSync(Tradition.MUSLIM), viewModel.archiveCatalog.value)
        assertEquals(2, widgetRefreshes)
    }

    @Test
    fun onlyWidgetSettingsRefreshTheWidget() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.setThemeMode(ThemeMode.DARK)
        viewModel.setUseDynamicColor(false)
        viewModel.setReadingFont(ReadingFont.SANS_SERIF)
        viewModel.setReadingTextSize(ReadingTextSize.LARGE)
        viewModel.setScreenPrivacyEnabled(true)
        assertEquals(0, widgetRefreshes)
        assertEquals(
            AppPreferences(
                themeMode = ThemeMode.DARK,
                useDynamicColor = false,
                readingFont = ReadingFont.SANS_SERIF,
                readingTextSize = ReadingTextSize.LARGE,
                screenPrivacyEnabled = true,
            ),
            viewModel.preferences.value,
        )

        viewModel.setDiscreetWidget(false)
        assertEquals(1, widgetRefreshes)
        viewModel.setDiscreetWidget(false)
        assertEquals(1, widgetRefreshes)
    }

    @Test
    fun todayFollowsTheDateAcrossMidnight() = runTest(dispatcher) {
        preferences.setTradition(Tradition.JEWISH)
        val viewModel = viewModel()
        val newYearsEve = viewModel.todayDevotional.value
        assertEquals(content.todaySync(Tradition.JEWISH, LocalDate.of(2026, 12, 31)), newYearsEve)

        date.value = LocalDate.of(2027, 1, 1)
        assertEquals(1, viewModel.todayDevotional.value?.day)
        assertNotEquals(newYearsEve, viewModel.todayDevotional.value)
        assertFalse(viewModel.isLoadingToday.value)
    }

    @Test
    fun noteEditsAreDebouncedAndNeverWrittenBeforeTheStoredNoteIsLoaded() = runTest(dispatcher) {
        userData.notes[noteId] = "stored"
        val viewModel = viewModel()

        // The editor is still empty here; writing it would wipe the stored note.
        viewModel.onNoteChanged(noteId, "")
        advanceTimeBy(1_000)
        assertTrue(userData.noteWrites.isEmpty())

        assertEquals("stored", viewModel.loadNote(noteId))
        viewModel.onNoteChanged(noteId, "stored a")
        advanceTimeBy(200)
        viewModel.onNoteChanged(noteId, "stored ab")
        advanceTimeBy(AppViewModel.NOTE_DEBOUNCE_MILLIS - 1)
        assertTrue("still inside the debounce window", userData.noteWrites.isEmpty())

        advanceTimeBy(2)
        assertEquals(listOf(noteId to "stored ab"), userData.noteWrites)
    }

    @Test
    fun flushWritesAWaitingNoteAtOnceAndOnlyOnce() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.loadNote(noteId)
        viewModel.onNoteChanged(noteId, "draft")
        assertEquals("an edit not yet written is what the editor reloads", "draft", viewModel.loadNote(noteId))

        viewModel.flushPendingNotes()
        assertEquals(listOf(noteId to "draft"), userData.noteWrites)

        advanceTimeBy(1_000)
        viewModel.flushPendingNotes()
        assertEquals(listOf(noteId to "draft"), userData.noteWrites)
        assertEquals(setOf(noteId), viewModel.notedIds.value)
    }

    @Test
    fun favoritesAreNewestFirstAcrossTraditions() = runTest(dispatcher) {
        preferences.setTradition(Tradition.CHRISTIAN)
        val viewModel = viewModel()
        viewModel.setFavorite("christian-1", true)
        viewModel.toggleFavorite("muslim-2")
        viewModel.setFavorite("no-such-reading", true)
        assertEquals(listOf("muslim-2", "christian-1"), viewModel.favoriteDevotionals.value.map { it.id })

        viewModel.toggleFavorite("muslim-2")
        assertEquals(listOf("christian-1"), viewModel.favoriteDevotionals.value.map { it.id })
    }

    @Test
    fun clearAllPrivateDataRemovesFavoritesAndNotesAndDropsWaitingEdits() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.setFavorite("christian-1", true)
        viewModel.loadNote(noteId)
        viewModel.onNoteChanged(noteId, "private")
        viewModel.flushPendingNotes()
        viewModel.onNoteChanged(noteId, "private, edited")

        viewModel.clearAllPrivateData().join()
        advanceTimeBy(1_000)

        assertTrue(viewModel.favoriteDevotionals.value.isEmpty())
        assertTrue(viewModel.favoriteIds.value.isEmpty())
        assertTrue(viewModel.notedIds.value.isEmpty())
        assertEquals("", viewModel.loadNote(noteId))
        assertEquals("the waiting edit was not written after the wipe", listOf(noteId to "private"), userData.noteWrites)
    }

    @Test
    fun pushedRoutesSurviveSavingAndDropWhatNoLongerDecodes() {
        val stack = listOf(Route.Detail("christian-1"), Route.Study("muslim-12"), Route.NeedToTalk, Route.About)
        assertEquals(stack, stack.map { it.encode() }.mapNotNull(Route::decode))
        assertNull(Route.decode("gone"))
    }
}

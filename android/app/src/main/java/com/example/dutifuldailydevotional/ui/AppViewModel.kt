package com.example.dutifuldailydevotional.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.dutifuldailydevotional.DevotionalWidget
import com.example.dutifuldailydevotional.data.content.AssetContentRepository
import com.example.dutifuldailydevotional.data.content.ContentRepository
import com.example.dutifuldailydevotional.data.storage.LocalUserDataRepository
import com.example.dutifuldailydevotional.data.storage.PreferencesRepository
import com.example.dutifuldailydevotional.data.storage.SharedPreferencesRepository
import com.example.dutifuldailydevotional.data.storage.UserDataRepository
import com.example.dutifuldailydevotional.data.time.CurrentDateObserver
import com.example.dutifuldailydevotional.model.AppPreferences
import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.model.ReadingFont
import com.example.dutifuldailydevotional.model.ReadingTextSize
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.ThemeMode
import com.example.dutifuldailydevotional.model.Tradition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * One set of repositories per process, so every activity instance sees the same favorites and notes
 * and the date observer outlives rotation.
 */
internal class AppDependencies private constructor(app: Context) {
    val content: ContentRepository = AssetContentRepository(app)
    val preferences: PreferencesRepository by lazy { SharedPreferencesRepository(app) }
    private val userDataLazy = lazy<UserDataRepository> { LocalUserDataRepository(app) }
    val userData: UserDataRepository by userDataLazy
    val dateObserver by lazy { CurrentDateObserver(app) }

    companion object {
        @Volatile
        private var instance: AppDependencies? = null

        fun get(context: Context): AppDependencies = instance ?: synchronized(this) {
            instance ?: AppDependencies(context.applicationContext).also { instance = it }
        }

        internal fun resetForTesting() {
            synchronized(this) {
                val current = instance
                if (current != null && current.userDataLazy.isInitialized()) {
                    (current.userData as? LocalUserDataRepository)?.close()
                }
                instance = null
            }
        }
    }
}

/**
 * State for every screen. The repositories do their own work on Dispatchers.IO, so nothing here blocks
 * the main thread. Call it from the main thread only: the note bookkeeping is not synchronized.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val userData: UserDataRepository,
    private val content: ContentRepository,
    val currentDate: StateFlow<LocalDate>,
    private val onWidgetRefreshNeeded: () -> Unit,
) : ViewModel() {
    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferences
    val notedIds: StateFlow<Set<String>> = userData.notedIds
    val isUsingInMemoryFallback: StateFlow<Boolean> = userData.isUsingInMemoryFallback

    private val tradition = preferences.map { it.selectedTradition }.distinctUntilChanged()

    private val loadingToday = MutableStateFlow(true)

    /** True until today's reading for the current tradition and date has been looked up. */
    val isLoadingToday: StateFlow<Boolean> = loadingToday.asStateFlow()

    /** Follows the tradition and the date, so an app left open across midnight moves to the new day. */
    val todayDevotional: StateFlow<Devotional?> = combine(tradition, currentDate, ::Pair)
        .onEach { loadingToday.value = true }
        .mapLatest { (tradition, date) ->
            tradition?.let { content.loadToday(it, date) }.also { loadingToday.value = false }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val loadingArchive = MutableStateFlow(true)
    val isLoadingArchive: StateFlow<Boolean> = loadingArchive.asStateFlow()

    val archiveCatalog: StateFlow<List<Devotional>> = tradition
        .onEach { loadingArchive.value = true }
        .mapLatest { tradition ->
            tradition?.let { content.loadDevotionals(it) }.orEmpty().also { loadingArchive.value = false }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteIds: StateFlow<Set<String>> = userData.favorites
        .map { records -> records.mapTo(HashSet()) { it.devotionalId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Newest first, as the repository orders them. Ids resolve in any tradition, not only the current one. */
    val favoriteDevotionals: StateFlow<List<Devotional>> = userData.favorites
        .mapLatest { records -> content.loadByIds(records.map { it.devotionalId }) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private class PendingNote(val text: String, val job: Job)

    private val pendingNotes = mutableMapOf<String, PendingNote>()
    private val loadedNotes = mutableSetOf<String>()
    private val writeOrder = Mutex()

    /** User writes must finish even if the screen or this ViewModel goes away, and land in the order they were made. */
    private fun persist(write: suspend () -> Unit): Job =
        viewModelScope.launch(NonCancellable) { writeOrder.withLock { write() } }

    suspend fun loadDevotional(devotionalId: String): Devotional? = content.loadById(devotionalId)

    suspend fun loadStudyContext(devotional: Devotional): Pair<SourceReference, TextDivision>? =
        content.loadDivision(devotional)

    suspend fun loadNote(devotionalId: String): String {
        // An edit still waiting to be written is newer than the stored note; the lock waits out writes in flight.
        val text = pendingNotes[devotionalId]?.text ?: writeOrder.withLock { userData.getNote(devotionalId) }
        loadedNotes += devotionalId
        return text
    }

    /** Saves [text] once typing pauses for [NOTE_DEBOUNCE_MILLIS]. */
    fun onNoteChanged(devotionalId: String, text: String) {
        // Until the stored note has been read, the editor's text is not the user's: never write it over the note.
        if (devotionalId !in loadedNotes) return
        pendingNotes.remove(devotionalId)?.job?.cancel()
        pendingNotes[devotionalId] = PendingNote(
            text,
            viewModelScope.launch {
                delay(NOTE_DEBOUNCE_MILLIS)
                pendingNotes.remove(devotionalId)
                persist { userData.setNote(devotionalId, text) }
            },
        )
    }

    /** Writes every waiting note now. Called when the Study screen closes and when the activity stops. */
    fun flushPendingNotes() {
        val waiting = pendingNotes.toMap()
        pendingNotes.clear()
        waiting.forEach { (devotionalId, note) ->
            note.job.cancel()
            persist { userData.setNote(devotionalId, note.text) }
        }
    }

    override fun onCleared() = flushPendingNotes()

    fun selectTradition(tradition: Tradition) {
        if (preferences.value.selectedTradition == tradition) return
        preferencesRepository.setTradition(tradition)
        onWidgetRefreshNeeded()
    }

    fun setDiscreetWidget(enabled: Boolean) {
        if (preferences.value.discreetWidget == enabled) return
        preferencesRepository.setDiscreetWidget(enabled)
        onWidgetRefreshNeeded()
    }

    fun setThemeMode(mode: ThemeMode) = preferencesRepository.setThemeMode(mode)
    fun setUseDynamicColor(enabled: Boolean) = preferencesRepository.setUseDynamicColor(enabled)
    fun setReadingFont(font: ReadingFont) = preferencesRepository.setReadingFont(font)
    fun setReadingTextSize(size: ReadingTextSize) = preferencesRepository.setReadingTextSize(size)
    fun setScreenPrivacyEnabled(enabled: Boolean) = preferencesRepository.setScreenPrivacyEnabled(enabled)

    fun setFavorite(devotionalId: String, favorite: Boolean) {
        persist { userData.setFavorite(devotionalId, favorite) }
    }

    fun toggleFavorite(devotionalId: String) = setFavorite(devotionalId, devotionalId !in favoriteIds.value)

    /** The returned job completes once favorites and notes are gone. */
    fun clearAllPrivateData(): Job {
        // A note still waiting to be written must not come back after the wipe.
        pendingNotes.values.forEach { it.job.cancel() }
        pendingNotes.clear()
        return persist { userData.clearAllPrivateData() }
    }

    companion object {
        const val NOTE_DEBOUNCE_MILLIS = 300L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val dependencies = AppDependencies.get(app)
                AppViewModel(
                    dependencies.preferences,
                    dependencies.userData,
                    dependencies.content,
                    dependencies.dateObserver.currentDate,
                    // The widget reads assets to redraw, so it is refreshed off the main thread.
                    onWidgetRefreshNeeded = { Dispatchers.IO.asExecutor().execute { DevotionalWidget.updateAll(app) } },
                )
            }
        }
    }
}

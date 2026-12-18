@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.dutifuldailydevotional.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.model.DeepLink
import com.example.dutifuldailydevotional.ui.AppViewModel
import com.example.dutifuldailydevotional.ui.screens.AboutScreen
import com.example.dutifuldailydevotional.ui.screens.ArchiveScreen
import com.example.dutifuldailydevotional.ui.screens.DevotionalDetail
import com.example.dutifuldailydevotional.ui.screens.FavoritesScreen
import com.example.dutifuldailydevotional.ui.screens.LoadedDevotional
import com.example.dutifuldailydevotional.ui.screens.NeedToTalkScreen
import com.example.dutifuldailydevotional.ui.screens.OnboardingScreen
import com.example.dutifuldailydevotional.ui.screens.SettingsScreen
import com.example.dutifuldailydevotional.ui.screens.StudyScreen
import com.example.dutifuldailydevotional.ui.screens.TodayScreen

enum class AppTab(@param:StringRes val label: Int, val icon: ImageVector, val testTag: String) {
    TODAY(R.string.tab_today, Icons.Filled.Home, "nav_today"),
    ARCHIVE(R.string.tab_archive, Icons.Filled.DateRange, "nav_archive"),
    FAVORITES(R.string.tab_favorites, Icons.Filled.Favorite, "nav_favorites"),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings, "nav_settings"),
}

/** A screen pushed over the tabs. */
sealed interface Route {
    data class Detail(val devotionalId: String) : Route
    data class Study(val devotionalId: String) : Route
    data object NeedToTalk : Route
    data object About : Route

    /** Text form, used for saved state and as the key of the screen's own saved state. */
    fun encode(): String = when (this) {
        is Detail -> "detail:$devotionalId"
        is Study -> "study:$devotionalId"
        NeedToTalk -> "talk"
        About -> "about"
    }

    companion object {
        fun decode(text: String): Route? = when {
            text == "talk" -> NeedToTalk
            text == "about" -> About
            text.startsWith("detail:") -> Detail(text.removePrefix("detail:"))
            text.startsWith("study:") -> Study(text.removePrefix("study:"))
            else -> null
        }
    }
}

/** Keeps the pushed screens across rotation and process death. An entry that no longer decodes is dropped. */
internal val RouteStackSaver: Saver<List<Route>, Any> = listSaver(
    save = { stack -> stack.map(Route::encode) },
    restore = { saved: List<String> -> saved.mapNotNull(Route::decode) },
)

private val WideLayoutMinWidth = 600.dp
private val ReadingMaxWidth = 720.dp

/**
 * The app shell: onboarding until a tradition is chosen, then four tabs with screens pushed over them.
 * Narrow windows get a bottom bar; windows 600dp and wider get a rail on the start edge.
 */
@Composable
fun DutifulApp(viewModel: AppViewModel, pendingDeepLink: DeepLink?, onDeepLinkHandled: () -> Unit) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    if (preferences.selectedTradition == null) {
        OnboardingScreen(onChoose = viewModel::selectTradition)
        return
    }

    var tab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    var stack by rememberSaveable(stateSaver = RouteStackSaver) { mutableStateOf(emptyList<Route>()) }
    // Each tab and pushed screen keeps its own scroll position and search text while it is off screen.
    val screenState = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    fun push(route: Route) {
        // A double tap must not push the same screen twice.
        if (stack.lastOrNull() != route) stack = stack + route
    }

    fun pop() {
        stack.lastOrNull()?.let { screenState.removeState(it.encode()) }
        stack = stack.dropLast(1)
    }

    fun showTab(target: AppTab) {
        stack.forEach { screenState.removeState(it.encode()) }
        stack = emptyList()
        tab = target
    }

    LaunchedEffect(pendingDeepLink) {
        if (pendingDeepLink == DeepLink.Today) {
            showTab(AppTab.TODAY)
            onDeepLinkHandled()
        }
    }
    // Back closes the pushed screen, then returns to Today, then leaves the app.
    BackHandler(enabled = stack.isNotEmpty() || tab != AppTab.TODAY) {
        if (stack.isNotEmpty()) pop() else tab = AppTab.TODAY
    }

    val top = stack.lastOrNull()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WideLayoutMinWidth
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail(
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                ) {
                    AppTab.entries.forEach { item ->
                        NavigationRailItem(
                            selected = item == tab,
                            onClick = { showTab(item) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.label)) },
                            modifier = Modifier.testTag(item.testTag),
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    // The rail already covers the start inset, so the bars and content must not add it again.
                    .consumeWindowInsets(
                        if (wide) WindowInsets.safeDrawing.only(WindowInsetsSides.Start) else WindowInsets(0),
                    ),
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(top.titleRes(tab))) },
                        navigationIcon = {
                            if (top != null) {
                                IconButton(onClick = ::pop) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.action_back),
                                    )
                                }
                            }
                        },
                        actions = {
                            if (top == null && tab == AppTab.TODAY) {
                                IconButton(
                                    onClick = { push(Route.NeedToTalk) },
                                    modifier = Modifier.testTag("need_to_talk_button"),
                                ) {
                                    Icon(Icons.Filled.Phone, contentDescription = stringResource(R.string.talk_title))
                                }
                            }
                        },
                    )
                },
                bottomBar = {
                    if (!wide && top == null) {
                        NavigationBar {
                            AppTab.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = item == tab,
                                    onClick = { showTab(item) },
                                    icon = { Icon(item.icon, contentDescription = null) },
                                    label = { Text(stringResource(item.label)) },
                                    modifier = Modifier.testTag(item.testTag),
                                )
                            }
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                // Includes the keyboard, so a pushed screen (the Study note) shrinks above it.
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        // With a bottom bar the scaffold pads for the bar only; this adds what the keyboard still covers.
                        .imePadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(Modifier.widthIn(max = ReadingMaxWidth).fillMaxSize()) {
                        screenState.SaveableStateProvider(top?.encode() ?: tab.name) {
                            when (top) {
                                null -> when (tab) {
                                    AppTab.TODAY -> TodayScreen(
                                        viewModel,
                                        snackbarHostState,
                                        onStudy = { push(Route.Study(it)) },
                                    )
                                    AppTab.ARCHIVE -> ArchiveScreen(viewModel, onOpen = { push(Route.Detail(it)) })
                                    AppTab.FAVORITES -> FavoritesScreen(
                                        viewModel,
                                        snackbarHostState,
                                        onOpen = { push(Route.Detail(it)) },
                                    )
                                    AppTab.SETTINGS -> SettingsScreen(
                                        viewModel,
                                        snackbarHostState,
                                        onNeedToTalk = { push(Route.NeedToTalk) },
                                        onAbout = { push(Route.About) },
                                    )
                                }
                                is Route.Detail -> LoadedDevotional(viewModel, top.devotionalId) { devotional ->
                                    DevotionalDetail(
                                        devotional,
                                        viewModel,
                                        snackbarHostState,
                                        onStudy = { push(Route.Study(devotional.id)) },
                                    )
                                }
                                is Route.Study -> LoadedDevotional(viewModel, top.devotionalId) { devotional ->
                                    StudyScreen(devotional, viewModel)
                                }
                                Route.NeedToTalk -> NeedToTalkScreen(snackbarHostState)
                                Route.About -> AboutScreen()
                            }
                        }
                    }
                }
            }
        }
    }
}

@StringRes
private fun Route?.titleRes(tab: AppTab): Int = when (this) {
    null -> tab.label
    is Route.Detail -> R.string.detail_title
    is Route.Study -> R.string.study_title
    Route.NeedToTalk -> R.string.talk_title
    Route.About -> R.string.about_title
}

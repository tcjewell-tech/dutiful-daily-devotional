package com.example.dutifuldailydevotional.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.ui.AppViewModel
import kotlinx.coroutines.launch

/** Favorites from every tradition, newest first. Each row names its tradition, since the user may have switched. */
@Composable
fun FavoritesScreen(viewModel: AppViewModel, snackbarHostState: SnackbarHostState, onOpen: (String) -> Unit) {
    val favorites by viewModel.favoriteDevotionals.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val removedMessage = stringResource(R.string.favorites_removed)
    val undoLabel = stringResource(R.string.action_undo)

    // A short list needs no search, and a hidden search must not keep filtering even if cleared directly to empty.
    val searchable = favorites.size > 3
    LaunchedEffect(searchable) { if (!searchable) query = "" }

    if (favorites.isEmpty()) {
        Text(
            stringResource(R.string.favorites_empty),
            modifier = Modifier.padding(24.dp).testTag("favorites_empty"),
        )
        return
    }
    val visible by remember(favorites, searchable) {
        derivedStateOf {
            val text = if (searchable) query.trim() else ""
            if (text.isEmpty()) favorites else favorites.filter { it.matches(text) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (searchable) {
            SearchField(
                query = query,
                onQueryChange = { query = it },
                hint = stringResource(R.string.favorites_search_hint),
                modifier = Modifier.testTag("favorites_search"),
            )
        }
        if (visible.isEmpty()) {
            Text(stringResource(R.string.archive_empty), modifier = Modifier.padding(24.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
            items(visible, key = { it.id }) { devotional ->
                ListItem(
                    overlineContent = { Text(devotional.tradition.displayName) },
                    headlineContent = { Text(devotional.theme) },
                    supportingContent = { Text(devotional.reference) },
                    trailingContent = {
                        IconButton(
                            onClick = {
                                viewModel.setFavorite(devotional.id, false)
                                snackbarHostState.currentSnackbarData?.dismiss()
                                scope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        message = removedMessage,
                                        actionLabel = undoLabel,
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.setFavorite(devotional.id, true)
                                    }
                                }
                            },
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.favorites_remove_action, devotional.theme),
                            )
                        }
                    },
                    modifier = Modifier
                        .animateItem()
                        .clickable { onOpen(devotional.id) }
                        .testTag("favorite_row_${devotional.id}"),
                )
            }
        }
    }
}

package com.example.dutifuldailydevotional.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.data.content.DevotionalProvider
import com.example.dutifuldailydevotional.ui.AppViewModel
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Every date from January 1 through today, newest first, with offline search. */
@Composable
fun ArchiveScreen(viewModel: AppViewModel, onOpen: (String) -> Unit) {
    val catalog by viewModel.archiveCatalog.collectAsStateWithLifecycle()
    val loading by viewModel.isLoadingArchive.collectAsStateWithLifecycle()
    val today by viewModel.currentDate.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val notedIds by viewModel.notedIds.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(catalog, today) {
        DevotionalProvider.datesThisYear(today).asReversed().mapNotNull { date ->
            DevotionalProvider.devotional(catalog, date)?.let { date to it }
        }
    }
    val visible by remember(entries) {
        derivedStateOf {
            val text = query.trim()
            if (text.isEmpty()) entries else entries.filter { (_, devotional) -> devotional.matches(text) }
        }
    }
    val format = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }

    Column(Modifier.fillMaxSize()) {
        SearchField(
            query = query,
            onQueryChange = { query = it },
            hint = stringResource(R.string.archive_search_hint),
            modifier = Modifier.testTag("archive_search"),
        )
        when {
            catalog.isEmpty() && loading -> Unit
            catalog.isEmpty() -> ContentUnavailable()
            visible.isEmpty() -> Text(stringResource(R.string.archive_empty), modifier = Modifier.padding(24.dp))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(visible, key = { (date, _) -> date.toString() }) { (date, devotional) ->
                    ListItem(
                        overlineContent = { Text(date.format(format)) },
                        headlineContent = { Text(devotional.theme) },
                        supportingContent = { Text(devotional.reference) },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (devotional.id in favoriteIds) {
                                    Icon(
                                        Icons.Filled.Favorite,
                                        contentDescription = stringResource(R.string.indicator_favorite),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (devotional.id in notedIds) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = stringResource(R.string.indicator_note),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        modifier = Modifier.clickable { onOpen(devotional.id) }.testTag("archive_row_$date"),
                    )
                }
            }
        }
    }
}

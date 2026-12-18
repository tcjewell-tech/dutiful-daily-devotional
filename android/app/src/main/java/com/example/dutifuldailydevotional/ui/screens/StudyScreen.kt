package com.example.dutifuldailydevotional.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.TextVerse
import com.example.dutifuldailydevotional.ui.AppViewModel
import kotlinx.coroutines.launch

private sealed interface StudyContext {
    data object Loading : StudyContext
    data object Unavailable : StudyContext
    data class Loaded(val reference: SourceReference, val division: TextDivision) : StudyContext
}

/** Items above the first verse: header, questions, note, "In context" heading. */
private const val ITEMS_BEFORE_VERSES = 4

/**
 * A lazy list, so a 286-verse surah or a long letter only composes the verses on screen.
 * The note lives in the ViewModel and the encrypted store, never in saved instance state.
 */
@Composable
fun StudyScreen(devotional: Devotional, viewModel: AppViewModel) {
    val usingFallback by viewModel.isUsingInMemoryFallback.collectAsStateWithLifecycle()
    // null until the stored note has been read; the field stays disabled so nothing can overwrite it.
    var note by remember(devotional.id) { mutableStateOf<String?>(null) }
    var context by remember(devotional.id) { mutableStateOf<StudyContext>(StudyContext.Loading) }
    LaunchedEffect(devotional.id) { note = viewModel.loadNote(devotional.id) }
    LaunchedEffect(devotional.id) {
        context = viewModel.loadStudyContext(devotional)
            ?.let { (reference, division) -> StudyContext.Loaded(reference, division) }
            ?: StudyContext.Unavailable
    }
    DisposableEffect(devotional.id) { onDispose { viewModel.flushPendingNotes() } }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val todaysPassage = stringResource(R.string.study_todays_passage)
    val loaded = context as? StudyContext.Loaded
    val firstHighlighted = remember(loaded) {
        loaded?.division?.verses?.indexOfFirst { loaded.reference.contains(it.number) } ?: -1
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("study_list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "header") {
            Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    devotional.theme,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(devotional.reference, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item(key = "questions") {
            Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading(stringResource(R.string.study_questions_heading))
                devotional.studyPrompts.forEachIndexed { index, prompt ->
                    Text("${index + 1}. $prompt", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        item(key = "note") {
            Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading(stringResource(R.string.study_note_heading))
                if (usingFallback) StorageFallbackBanner()
                OutlinedTextField(
                    value = note.orEmpty(),
                    onValueChange = {
                        note = it
                        viewModel.onNoteChanged(devotional.id, it)
                    },
                    enabled = note != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).testTag("study_note_input"),
                    label = { Text(stringResource(R.string.study_note_label)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        autoCorrectEnabled = false,
                    ),
                )
                Text(
                    stringResource(R.string.study_note_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "context") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionHeading(stringResource(R.string.study_context_heading))
                if (firstHighlighted >= 0) {
                    AssistChip(
                        onClick = {
                            scope.launch { listState.animateScrollToItem(ITEMS_BEFORE_VERSES + firstHighlighted) }
                        },
                        label = { Text(stringResource(R.string.study_jump_to_passage)) },
                        modifier = Modifier.testTag("study_jump_button"),
                    )
                }
            }
        }
        when (val current = context) {
            StudyContext.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            // Full text not bundled, or the reference cannot be parsed: show the passage alone.
            StudyContext.Unavailable -> item(key = "passage_only") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.study_fallback_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("study_fallback_warning"),
                    )
                    Text(devotional.passageText, style = MaterialTheme.typography.bodyLarge)
                    Text(devotional.reference, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is StudyContext.Loaded -> items(current.division.verses, key = { it.number }) { verse ->
                VerseRow(verse, highlighted = current.reference.contains(verse.number), todaysPassage = todaysPassage)
            }
        }
    }
}

@Composable
private fun StorageFallbackBanner() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().testTag("study_fallback_banner"),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null)
            Text(stringResource(R.string.study_storage_fallback), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun VerseRow(verse: TextVerse, highlighted: Boolean, todaysPassage: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (highlighted) colors.primaryContainer else Color.Transparent,
        contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (highlighted) Modifier.testTag("study_verse_highlighted_${verse.number}") else Modifier)
            .semantics(mergeDescendants = true) { if (highlighted) stateDescription = todaysPassage },
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                verse.number.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) colors.onPrimaryContainer else colors.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(verse.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

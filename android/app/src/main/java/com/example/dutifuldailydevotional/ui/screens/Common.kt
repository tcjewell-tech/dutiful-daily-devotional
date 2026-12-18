package com.example.dutifuldailydevotional.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.ui.AppViewModel

@Composable
internal fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
internal fun ContentUnavailable() {
    Text(stringResource(R.string.content_unavailable), modifier = Modifier.padding(24.dp))
}

/** Looks a reading up by id off the main thread. Shows nothing while loading, and a notice if it is gone. */
@Composable
internal fun LoadedDevotional(
    viewModel: AppViewModel,
    devotionalId: String,
    content: @Composable (Devotional) -> Unit,
) {
    var loaded by remember(devotionalId) { mutableStateOf(false) }
    var devotional by remember(devotionalId) { mutableStateOf<Devotional?>(null) }
    LaunchedEffect(devotionalId) {
        devotional = viewModel.loadDevotional(devotionalId)
        loaded = true
    }
    val current = devotional
    when {
        current != null -> content(current)
        loaded -> ContentUnavailable()
    }
}

/** Offline search over what is already on screen: theme, passage text or reference. */
internal fun Devotional.matches(query: String): Boolean =
    theme.contains(query, ignoreCase = true) ||
        passageText.contains(query, ignoreCase = true) ||
        reference.contains(query, ignoreCase = true)

@Composable
internal fun SearchField(query: String, onQueryChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { contentDescription = hint },
        // One line whatever the font size: a wrapped hint would double the field's height.
        placeholder = {
            Text(hint, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear))
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

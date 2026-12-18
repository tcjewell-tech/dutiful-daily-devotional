package com.example.dutifuldailydevotional.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.ui.AppViewModel
import kotlinx.coroutines.launch

/** One reading wired to the app state. Used by Today and by the Archive and Favorites detail screens. */
@Composable
fun DevotionalDetail(
    devotional: Devotional,
    viewModel: AppViewModel,
    snackbarHostState: SnackbarHostState,
    onStudy: () -> Unit,
    dateLabel: String? = null,
) {
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val notedIds by viewModel.notedIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noShareTarget = stringResource(R.string.error_no_share_target)
    DevotionalDetailContent(
        devotional = devotional,
        isFavorite = devotional.id in favoriteIds,
        hasNote = devotional.id in notedIds,
        onStudy = onStudy,
        onToggleFavorite = { viewModel.toggleFavorite(devotional.id) },
        onShare = {
            if (!shareText(context, devotional.shareText)) {
                scope.launch { snackbarHostState.showSnackbar(noShareTarget) }
            }
        },
        dateLabel = dateLabel,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevotionalDetailContent(
    devotional: Devotional,
    isFavorite: Boolean,
    hasNote: Boolean,
    onStudy: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    dateLabel: String? = null,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (dateLabel != null) {
            Text(dateLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            devotional.theme,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("devotional_theme").semantics { heading() },
        )
        // Read as one unit by TalkBack: the passage, then where it is from.
        Column(
            Modifier.testTag("devotional_passage").semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(devotional.passageText, style = MaterialTheme.typography.titleLarge)
            Text(
                devotional.reference,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()
        Text(devotional.reflection, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onStudy, modifier = Modifier.testTag("study_button")) {
            Text(stringResource(R.string.today_study_action))
        }
        if (hasNote) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.today_note_saved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onToggleFavorite, modifier = Modifier.testTag("favorite_button")) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(if (isFavorite) R.string.today_remove_favorite else R.string.today_add_favorite))
            }
            OutlinedButton(onClick = onShare, modifier = Modifier.testTag("share_button")) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.action_share))
            }
        }
    }
}

/** User-initiated only, through the system share sheet. False when nothing on the device can take the text. */
private fun shareText(context: Context, text: String): Boolean = try {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
    true
} catch (_: ActivityNotFoundException) {
    false
}

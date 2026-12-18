package com.example.dutifuldailydevotional.ui.screens

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.model.ReadingFont
import com.example.dutifuldailydevotional.model.ReadingTextSize
import com.example.dutifuldailydevotional.model.ThemeMode
import com.example.dutifuldailydevotional.model.Tradition
import com.example.dutifuldailydevotional.ui.AppViewModel
import kotlinx.coroutines.launch

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_mode_system
        ThemeMode.LIGHT -> R.string.theme_mode_light
        ThemeMode.DARK -> R.string.theme_mode_dark
    }

private val ReadingFont.label: Int
    get() = when (this) {
        ReadingFont.SERIF -> R.string.reading_font_serif
        ReadingFont.SANS_SERIF -> R.string.reading_font_sans_serif
    }

private val ReadingTextSize.label: Int
    get() = when (this) {
        ReadingTextSize.SMALL -> R.string.text_size_small
        ReadingTextSize.DEFAULT -> R.string.text_size_default
        ReadingTextSize.LARGE -> R.string.text_size_large
        ReadingTextSize.EXTRA_LARGE -> R.string.text_size_extra_large
    }

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    snackbarHostState: SnackbarHostState,
    onNeedToTalk: () -> Unit,
    onAbout: () -> Unit,
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Not saved: a confirmation left open must not come back when the user returns to this tab later.
    var confirmClear by remember { mutableStateOf(false) }
    val clearedMessage = stringResource(R.string.clear_data_done)
    // Wallpaper colors exist from Android 12.
    val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        SectionTitle(R.string.settings_tradition)
        Column(Modifier.selectableGroup()) {
            Tradition.entries.forEach { tradition ->
                val selected = tradition == preferences.selectedTradition
                ListItem(
                    headlineContent = { Text(tradition.displayName) },
                    supportingContent = { Text(tradition.sourceName) },
                    leadingContent = { RadioButton(selected = selected, onClick = null) },
                    modifier = Modifier
                        .selectable(selected, role = Role.RadioButton) { viewModel.selectTradition(tradition) }
                        .testTag("settings_tradition_${tradition.key}"),
                )
            }
        }

        HorizontalDivider()
        SectionTitle(R.string.settings_appearance)
        ChoiceRow(
            title = R.string.settings_theme_mode,
            options = ThemeMode.entries,
            selected = preferences.themeMode,
            label = { it.label },
            tag = "settings_theme_mode",
            onSelect = viewModel::setThemeMode,
        )
        SwitchRow(
            title = R.string.settings_dynamic_color,
            summary = if (dynamicColorAvailable) {
                R.string.settings_dynamic_color_summary
            } else {
                R.string.settings_dynamic_color_unavailable
            },
            checked = dynamicColorAvailable && preferences.useDynamicColor,
            enabled = dynamicColorAvailable,
            tag = "settings_dynamic_color",
            onCheckedChange = viewModel::setUseDynamicColor,
        )
        ChoiceRow(
            title = R.string.settings_reading_font,
            options = ReadingFont.entries,
            selected = preferences.readingFont,
            label = { it.label },
            tag = "settings_reading_font",
            onSelect = viewModel::setReadingFont,
        )
        ChoiceRow(
            title = R.string.settings_text_size,
            options = ReadingTextSize.entries,
            selected = preferences.readingTextSize,
            label = { it.label },
            tag = "settings_text_size",
            onSelect = viewModel::setReadingTextSize,
        )

        HorizontalDivider()
        SectionTitle(R.string.settings_privacy)
        SwitchRow(
            title = R.string.settings_discreet_widget,
            summary = R.string.settings_discreet_widget_summary,
            checked = preferences.discreetWidget,
            tag = "settings_discreet_widget",
            onCheckedChange = viewModel::setDiscreetWidget,
        )
        SwitchRow(
            title = R.string.settings_screen_privacy,
            summary = R.string.settings_screen_privacy_summary,
            checked = preferences.screenPrivacyEnabled,
            tag = "settings_screen_privacy",
            onCheckedChange = viewModel::setScreenPrivacyEnabled,
        )
        ListItem(
            headlineContent = {
                Text(stringResource(R.string.settings_clear_data), color = MaterialTheme.colorScheme.error)
            },
            supportingContent = { Text(stringResource(R.string.settings_clear_data_summary)) },
            modifier = Modifier
                .clickable(role = Role.Button) { confirmClear = true }
                .testTag("settings_clear_data"),
        )

        HorizontalDivider()
        SectionTitle(R.string.settings_support)
        ListItem(
            headlineContent = { Text(stringResource(R.string.talk_title)) },
            modifier = Modifier.clickable(role = Role.Button, onClick = onNeedToTalk).testTag("settings_need_to_talk"),
        )

        HorizontalDivider()
        SectionTitle(R.string.settings_about)
        ListItem(
            headlineContent = { Text(stringResource(R.string.about_title)) },
            modifier = Modifier.clickable(role = Role.Button, onClick = onAbout).testTag("settings_about"),
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_data_confirm_title)) },
            text = { Text(stringResource(R.string.clear_data_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        scope.launch {
                            viewModel.clearAllPrivateData().join()
                            snackbarHostState.showSnackbar(clearedMessage)
                        }
                    },
                    modifier = Modifier.testTag("settings_clear_data_confirm"),
                ) {
                    Text(stringResource(R.string.clear_data_confirm_action), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

/** The whole row toggles, so the touch target is the row and TalkBack reads it as one switch. */
@Composable
private fun SwitchRow(
    @StringRes title: Int,
    @StringRes summary: Int,
    checked: Boolean,
    tag: String,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(summary)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .testTag(tag),
    )
}

/** A row showing the current choice; tapping it opens a dialog with one radio row per option. */
@Composable
private fun <T> ChoiceRow(
    @StringRes title: Int,
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    tag: String,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(label(selected))) },
        modifier = Modifier.clickable(role = Role.Button) { open = true }.testTag(tag),
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(title)) },
            text = {
                Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                    options.forEachIndexed { index, option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(option == selected, role = Role.RadioButton) {
                                    onSelect(option)
                                    open = false
                                }
                                .testTag("${tag}_option_$index"),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = option == selected, onClick = null)
                            Text(stringResource(label(option)))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

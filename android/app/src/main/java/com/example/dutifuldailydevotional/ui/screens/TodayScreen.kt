package com.example.dutifuldailydevotional.ui.screens

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dutifuldailydevotional.ui.AppViewModel
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun TodayScreen(viewModel: AppViewModel, snackbarHostState: SnackbarHostState, onStudy: (String) -> Unit) {
    val devotional by viewModel.todayDevotional.collectAsStateWithLifecycle()
    val loading by viewModel.isLoadingToday.collectAsStateWithLifecycle()
    val date by viewModel.currentDate.collectAsStateWithLifecycle()
    val format = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    val today = devotional
    when {
        // A new reading (after midnight, or another tradition) starts from the top.
        today != null -> key(today.id) {
            DevotionalDetail(
                devotional = today,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onStudy = { onStudy(today.id) },
                dateLabel = date.format(format),
            )
        }
        !loading -> ContentUnavailable()
    }
}

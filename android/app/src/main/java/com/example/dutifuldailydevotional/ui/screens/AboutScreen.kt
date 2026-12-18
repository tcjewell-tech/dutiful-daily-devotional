package com.example.dutifuldailydevotional.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dutifuldailydevotional.R
import com.example.dutifuldailydevotional.model.Tradition

@Composable
fun AboutScreen() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionHeading(stringResource(R.string.about_privacy_heading))
        Text(stringResource(R.string.about_privacy_body), style = MaterialTheme.typography.bodyLarge)
        SectionHeading(stringResource(R.string.about_sources_heading))
        Tradition.entries.forEach { tradition ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tradition.displayName, style = MaterialTheme.typography.titleSmall)
                Text(tradition.sourceAttribution, style = MaterialTheme.typography.bodyMedium)
            }
        }
        SectionHeading(stringResource(R.string.about_reflections_heading))
        Text(stringResource(R.string.about_reflections_body), style = MaterialTheme.typography.bodyLarge)
    }
}

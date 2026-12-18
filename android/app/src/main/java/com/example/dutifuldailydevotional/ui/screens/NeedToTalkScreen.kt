package com.example.dutifuldailydevotional.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.dutifuldailydevotional.R
import kotlinx.coroutines.launch

/** Static and offline. The only action opens the phone dialer; the user places the call. */
@Composable
fun NeedToTalkScreen(snackbarHostState: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noDialer = stringResource(R.string.error_no_dialer)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.talk_intro), style = MaterialTheme.typography.bodyLarge)
        SectionHeading(stringResource(R.string.talk_crisis_line_heading))
        Button(
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:988".toUri()))
                } catch (_: ActivityNotFoundException) {
                    // Tablets and locked-down devices may have no dialer: say the number instead of failing silently.
                    scope.launch { snackbarHostState.showSnackbar(noDialer) }
                }
            },
            modifier = Modifier.testTag("talk_call_button"),
        ) {
            Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.talk_call_action))
        }
        Text(stringResource(R.string.talk_text_line), style = MaterialTheme.typography.bodyLarge)
        SectionHeading(stringResource(R.string.talk_chaplain_heading))
        Text(stringResource(R.string.talk_chaplain_body), style = MaterialTheme.typography.bodyLarge)
    }
}

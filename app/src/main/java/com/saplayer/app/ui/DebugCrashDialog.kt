package com.saplayer.app.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.saplayer.app.BuildConfig
import com.saplayer.app.DebugCrashReporter
import com.saplayer.app.R
import com.saplayer.app.ui.theme.Sizes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shows the last debug crash report once on launch and deletes it when closed. */
@Composable
fun DebugCrashDialog() {
    if (!BuildConfig.DEBUG) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        report = withContext(Dispatchers.IO) {
            DebugCrashReporter.readReport(context)
        }
    }

    val visibleReport = report ?: return
    AlertDialog(
        onDismissRequest = {
            report = null
            scope.launch(Dispatchers.IO) { DebugCrashReporter.clearReport(context) }
        },
        title = { Text(stringResource(R.string.debug_crash_title)) },
        text = {
            Text(
                text = visibleReport,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .heightIn(max = Sizes.dialogListMaxHeight)
                    .verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    DebugCrashReporter.copyToClipboard(context, visibleReport)
                },
            ) {
                Text(stringResource(R.string.debug_crash_copy))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    report = null
                    scope.launch(Dispatchers.IO) { DebugCrashReporter.clearReport(context) }
                },
            ) {
                Text(stringResource(R.string.debug_crash_close))
            }
        },
    )
}

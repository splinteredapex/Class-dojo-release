package com.splinteredapex.calmdojo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.splinteredapex.calmdojo.BuildConfig
import com.splinteredapex.calmdojo.data.UpdateInfo
import com.splinteredapex.calmdojo.data.Updater
import kotlinx.coroutines.launch

@Composable
fun UpdateDialog(info: UpdateInfo, onLater: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!info.mandatory && progress == null) onLater() },
        properties = DialogProperties(dismissOnBackPress = !info.mandatory, dismissOnClickOutside = false),
        title = { Text("Update available") },
        text = {
            Column {
                Text("${BuildConfig.VERSION_NAME} → ${info.versionName}", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("What's new", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                    Text(info.notes, style = MaterialTheme.typography.bodyMedium)
                }
                progress?.let {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(progress = { it }, Modifier.fillMaxWidth())
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(enabled = progress == null, onClick = {
                if (!Updater.canInstall(ctx)) {
                    error = "Allow Calm Dojo to install updates, then tap Update again."
                    Updater.openInstallPermission(ctx)
                    return@Button
                }
                error = null
                progress = 0f
                scope.launch {
                    runCatching { Updater.download(ctx, info) { p -> progress = p } }
                        .onSuccess { Updater.install(ctx, it); progress = null }
                        .onFailure { error = it.message ?: "Download failed"; progress = null }
                }
            }) { Text("Update") }
        },
        dismissButton = if (info.mandatory) null else {
            { TextButton(enabled = progress == null, onClick = onLater) { Text("Later") } }
        },
    )
}

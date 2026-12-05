package com.splinteredapex.calmdojo.ui

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.splinteredapex.calmdojo.BuildConfig
import com.splinteredapex.calmdojo.Graph
import com.splinteredapex.calmdojo.data.Delivery
import com.splinteredapex.calmdojo.sync.SyncScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onOpenWeb: () -> Unit) {
    val s = Graph.settings
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    var critical by remember { mutableStateOf(s.critical) }
    var events by remember { mutableStateOf(s.events) }
    var breaksQuiet by remember { mutableStateOf(s.criticalBreaksQuiet) }
    var about by remember { mutableStateOf(s.aboutChild) }
    var klass by remember { mutableStateOf(s.classPosts) }
    var points by remember { mutableStateOf(s.points) }
    var digest by remember { mutableIntStateOf(s.digestHour) }
    var qs by remember { mutableIntStateOf(s.quietStart) }
    var qe by remember { mutableIntStateOf(s.quietEnd) }
    var every by remember { mutableIntStateOf(s.syncMinutes) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }
    val name = vm.selected?.displayName ?: "my child"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item { Section("Notifications") }
            item {
                Group {
                    DeliveryRow("Critical", "Closures, cancellations, urgent notices, things due today or tomorrow", critical) { critical = it; s.critical = it }
                    Divider()
                    DeliveryRow("About $name", "Private posts, posts that tag or mention them", about) { about = it; s.aboutChild = it }
                    Divider()
                    DeliveryRow("Events", "Posts with upcoming dates", events) { events = it; s.events = it }
                    Divider()
                    DeliveryRow("Info only", "Everything else from class and school", klass) { klass = it; s.classPosts = it }
                    Divider()
                    DeliveryRow("Points changes", "When $name gains or loses points", points) { points = it; s.points = it }
                }
            }
            item {
                Group {
                    Stepper("Daily digest at", hour(digest)) { digest = (digest + it + 24) % 24; s.digestHour = digest }
                    Divider()
                    Row(Modifier.fillMaxWidth().clickable { breaksQuiet = !breaksQuiet; s.criticalBreaksQuiet = breaksQuiet }
                        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Critical can break quiet hours", style = MaterialTheme.typography.bodyLarge)
                            Text("e.g. a snow closure at 6:30am", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = breaksQuiet, onCheckedChange = { breaksQuiet = it; s.criticalBreaksQuiet = it })
                    }
                    Divider()
                    Stepper("Quiet from", hour(qs)) { qs = (qs + it + 24) % 24; s.quietStart = qs }
                    Divider()
                    Stepper("Quiet until", hour(qe)) { qe = (qe + it + 24) % 24; s.quietEnd = qe }
                    Divider()
                    Column(Modifier.padding(16.dp)) {
                        Text("Check for updates every", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(8.dp))
                        val opts = listOf(30 to "30 min", 60 to "1 hour", 180 to "3 hours")
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            opts.forEachIndexed { i, (m, label) ->
                                SegmentedButton(selected = every == m, onClick = {
                                    every = m; s.syncMinutes = m; SyncScheduler.schedule(ctx)
                                }, shape = SegmentedButtonDefaults.itemShape(i, opts.size)) { Text(label) }
                            }
                        }
                    }
                    Divider()
                    Link("Sound & vibration per category") {
                        ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                    }
                }
            }
            item {
                Text("Instant alerts that arrive in quiet hours are held and delivered as one notification afterwards.",
                    Modifier.padding(horizontal = 8.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { Section("ClassDojo") }
            item {
                Group {
                    Link("Open ClassDojo website (messages, events)", onOpenWeb)
                    Divider()
                    Link("Diagnostics") { showDiag = true }
                    Divider()
                    Link("Sign out") { confirmSignOut = true }
                }
            }
            item {
                Text("Calm Dojo ${BuildConfig.VERSION_NAME} · unofficial, personal use",
                    Modifier.fillMaxWidth().padding(24.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Sign out?") },
        text = { Text("This removes your saved session and cached posts from this phone.") },
        confirmButton = { TextButton(onClick = { confirmSignOut = false; vm.signOut(); onBack() }) { Text("Sign out") } },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
    )
    if (showDiag) AlertDialog(
        onDismissRequest = { showDiag = false },
        title = { Text("Diagnostics") },
        text = {
            Column {
                Text("Last background check: ${s.lastSync ?: "not yet"}")
                Text("Parent id found: ${if (s.parentId != null) "yes" else "no"}")
                Spacer(Modifier.height(8.dp))
                Text("ClassDojo endpoints seen:", style = MaterialTheme.typography.labelLarge)
                Text(s.discovered.joinToString("\n").ifBlank { "none yet (open the website once)" },
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { showDiag = false }) { Text("Close") } },
    )
}

private fun hour(h: Int) = java.time.LocalTime.of(h, 0).format(java.time.format.DateTimeFormatter.ofPattern("h a")).lowercase()

@Composable private fun Section(t: String) =
    Text(t.uppercase(), Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable private fun Group(content: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth().padding(bottom = 8.dp), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface) { Column { content() } }

@Composable private fun Divider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun DeliveryRow(title: String, sub: String, value: Delivery, onPick: (Delivery) -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        val all = Delivery.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            all.forEachIndexed { i, d ->
                SegmentedButton(selected = value == d, onClick = { onPick(d) },
                    shape = SegmentedButtonDefaults.itemShape(i, all.size)) { Text(d.label, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun Stepper(title: String, value: String, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = { onStep(-1) }) { Text("−") }
        Text(value, Modifier.width(64.dp).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        OutlinedButton(onClick = { onStep(1) }) { Text("+") }
    }
}

@Composable
private fun Link(title: String, onClick: () -> Unit) =
    Text(title, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), style = MaterialTheme.typography.bodyLarge)

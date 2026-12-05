package com.splinteredapex.calmdojo.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splinteredapex.calmdojo.data.ActionItem
import com.splinteredapex.calmdojo.data.EventItem
import com.splinteredapex.calmdojo.data.Insight
import com.splinteredapex.calmdojo.sync.CalendarLink
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlannerScaffold(title: String, subtitle: String, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                })
        },
        content = content,
    )
}

@Composable
private fun Header(t: String) = Text(t.uppercase(), Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp),
    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Group(content: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface) { Column(Modifier.padding(vertical = 4.dp, horizontal = 4.dp)) { content() } }

@Composable
private fun Blank(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---- To do ---------------------------------------------------------------------------------

@Composable
fun TodoScreen(vm: MainViewModel) {
    val today = LocalDate.now()
    val endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    val all = vm.actions
    val open = all.filter { it.first.id !in vm.done && (it.first.due == null || !it.first.due!!.isBefore(today.minusDays(14))) }
    val doneItems = all.filter { it.first.id in vm.done }
    var showDone by rememberSaveable { mutableStateOf(false) }

    val groups = linkedMapOf<String, MutableList<Pair<ActionItem, Insight>>>()
    open.sortedWith(compareBy({ it.first.due == null }, { it.first.due })).forEach { pair ->
        val d = pair.first.due
        val key = when {
            d == null -> "No date"
            d.isBefore(today) -> "Overdue"
            d == today -> "Today"
            d == today.plusDays(1) -> "Tomorrow"
            !d.isAfter(endOfWeek) -> "This week"
            else -> "Later"
        }
        groups.getOrPut(key) { mutableListOf() } += pair
    }

    PlannerScaffold("To do", if (open.isEmpty()) "Nothing outstanding" else "${open.size} thing${if (open.size == 1) "" else "s"} to sort") { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (open.isEmpty()) item { Blank("Nothing to do", "Forms, payments and things to bring will appear here.") }
            groups.forEach { (label, list) ->
                item("h_$label") { Header(label) }
                item("g_$label") {
                    Group { list.forEach { (a, i) -> ActionRow(a, false, i.post.sender) { vm.toggleDone(a.id) } } }
                }
            }
            if (doneItems.isNotEmpty()) {
                item("done_h") {
                    Text(if (showDone) "Hide done (${doneItems.size})" else "Show done (${doneItems.size})",
                        Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(20.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (showDone) item("done") {
                    Group { doneItems.forEach { (a, i) -> ActionRow(a, true, i.post.sender) { vm.toggleDone(a.id) } } }
                }
            }
        }
    }
}

// ---- Timeline ------------------------------------------------------------------------------

private sealed interface Entry { val date: LocalDate }
private data class Ev(val e: EventItem, val i: Insight) : Entry { override val date get() = e.date }
private data class Due(val a: ActionItem, val i: Insight) : Entry { override val date get() = a.due!! }

private val dayHead = DateTimeFormatter.ofPattern("EEEE d MMMM")
private val clock = DateTimeFormatter.ofPattern("h:mm a")

@Composable
fun TimelineScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var showPast by rememberSaveable { mutableStateOf(false) }
    val name = vm.selected?.displayName ?: "Child"

    val entries: List<Entry> = vm.events.map { Ev(it.first, it.second) } +
        vm.actions.filter { it.first.due != null && it.first.id !in vm.done }
            // Skip deadlines already represented by an event on the same day from the same post.
            .filter { (a, i) -> i.events.none { it.date == a.due } }
            .map { Due(it.first, it.second) }
    val upcoming = entries.filter { !it.date.isBefore(today) }.groupBy { it.date }.toSortedMap()
    val past = entries.filter { it.date.isBefore(today) && it.date.isAfter(today.minusDays(30)) }
        .groupBy { it.date }.toSortedMap(compareByDescending { it })

    PlannerScaffold("Timeline", if (upcoming.isEmpty()) "No upcoming dates" else "${upcoming.values.sumOf { it.size }} coming up") { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (upcoming.isEmpty()) item { Blank("Nothing coming up", "Dates mentioned in school posts appear here.") }
            upcoming.forEach { (d, list) -> dayBlock(d, list, today, ctx, name, vm::toggleDone) }
            if (past.isNotEmpty()) {
                item("past") {
                    Text(if (showPast) "Hide past" else "Show past 30 days",
                        Modifier.fillMaxWidth().clickable { showPast = !showPast }.padding(20.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (showPast) past.forEach { (d, list) -> dayBlock(d, list, today, ctx, name, vm::toggleDone) }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.dayBlock(
    d: LocalDate, list: List<Entry>, today: LocalDate, ctx: android.content.Context,
    name: String, onToggle: (String) -> Unit,
) {
    val label = when (d) {
        today -> "Today · " + d.format(dayHead)
        today.plusDays(1) -> "Tomorrow · " + d.format(dayHead)
        else -> d.format(dayHead)
    }
    item("d_$d") { Header(label) }
    item("l_$d") {
        Group {
            list.sortedBy { (it as? Ev)?.e?.start }.forEach { entry ->
                when (entry) {
                    is Ev -> Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.e.start?.format(clock)?.lowercase() ?: "All day", Modifier.width(64.dp),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        Column(Modifier.weight(1f)) {
                            Text(entry.e.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(entry.i.post.sender, entry.i.post.context).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        CategoryTag(entry.i.category, name)
                        IconButton(onClick = { CalendarLink.open(ctx, entry.e, entry.i.post) }) {
                            Icon(Icons.Default.DateRange, "Add to calendar", Modifier.size(20.dp))
                        }
                    }
                    is Due -> ActionRow(entry.a, false, entry.i.post.sender) { onToggle(entry.a.id) }
                }
            }
        }
    }
}

package com.splinteredapex.calmdojo.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.splinteredapex.calmdojo.data.ActionItem
import com.splinteredapex.calmdojo.data.Attachment
import com.splinteredapex.calmdojo.data.Category
import com.splinteredapex.calmdojo.data.Child
import com.splinteredapex.calmdojo.data.EventItem
import com.splinteredapex.calmdojo.data.Insight
import com.splinteredapex.calmdojo.sync.CalendarLink
import com.splinteredapex.calmdojo.ui.theme.categoryColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    vm: MainViewModel,
    snackbar: SnackbarHostState,
    onOpenSettings: () -> Unit,
    onOpenMedia: (List<Attachment>, Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val scope = rememberCoroutineScope()
    val child = vm.selected
    val name = child?.displayName ?: "Child"

    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd) { if (nearEnd) vm.loadMore() }

    fun clear(id: String) {
        vm.dismiss(id)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar("Cleared", "Undo", withDismissAction = false) == SnackbarResult.ActionPerformed) vm.restore(id)
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(child?.displayName ?: "School", style = MaterialTheme.typography.headlineSmall)
                        Text(greeting(), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    child?.points?.let { PointsPill(it) }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Settings") }
                }
            )
        }
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = vm.refreshing,
            onRefresh = vm::refresh,
            modifier = Modifier.padding(pad).fillMaxSize()
        ) {
            val feed = vm.feed
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                if (vm.children.size > 1) item("kids") { ChildSwitcher(vm.children, child?.id, vm::selectChild) }
                item("filters") {
                    Filters(vm.filter, name, vm.sortByPriority, onSort = vm::toggleSort) { vm.filter = it }
                }
                vm.error?.let { msg -> item("err") { Banner(msg) } }
                if (feed.isEmpty() && !vm.refreshing) item("empty") { Empty(vm.filter) }
                if (vm.filter == Filter.ALL && feed.isNotEmpty()) item("hint") {
                    Text("Swipe right to mark important · left to clear",
                        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                items(feed, key = { it.post.id }) { ins ->
                    SwipeCard(
                        ins = ins,
                        pinned = ins.post.id in vm.pinned,
                        cleared = vm.filter == Filter.CLEARED,
                        onPin = { vm.togglePin(ins.post.id) },
                        onClear = { if (vm.filter == Filter.CLEARED) vm.restore(ins.post.id) else clear(ins.post.id) },
                    ) {
                        InsightCard(
                            ins, name,
                            isNew = vm.newSince > 0 && ins.post.time.toEpochMilli() > vm.newSince,
                            pinned = ins.post.id in vm.pinned,
                            done = vm.done,
                            onToggleDone = vm::toggleDone,
                            onOpenMedia = onOpenMedia,
                        )
                    }
                }
                if (vm.loadingMore) item("more") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeCard(
    ins: Insight, pinned: Boolean, cleared: Boolean,
    onPin: () -> Unit, onClear: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> { onPin(); false }
                SwipeToDismissBoxValue.EndToStart -> { onClear(); true }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        positionalThreshold = { it * 0.35f },
    )
    SwipeToDismissBox(
        state = state,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        backgroundContent = {
            val dir = state.dismissDirection
            val (bg, fg, label, icon, align) = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> SwipeBg(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary,
                    if (pinned) "Unmark" else "Important", Icons.Default.Star, Alignment.CenterStart)
                else -> SwipeBg(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant,
                    if (cleared) "Restore" else "Clear", Icons.Default.Close, Alignment.CenterEnd)
            }
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(bg).padding(horizontal = 24.dp), contentAlignment = align) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = fg)
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = fg, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) { content() }
}

private data class SwipeBg(
    val bg: Color, val fg: Color, val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector, val align: Alignment,
)

private fun greeting(): String {
    val h = java.time.LocalTime.now().hour
    return when { h < 12 -> "Good morning"; h < 18 -> "Good afternoon"; else -> "Good evening" }
}

@Composable
private fun PointsPill(points: Int) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
        Text("$points pts", Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun ChildSwitcher(kids: List<Child>, selected: String?, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        kids.forEach { k ->
            FilterChip(selected = k.id == selected, onClick = { onSelect(k.id) },
                label = { Text(k.displayName) }, leadingIcon = { Avatar(k.avatarUrl, k.displayName, 20) })
        }
    }
}

@Composable
private fun Filters(current: Filter, name: String, priority: Boolean, onSort: () -> Unit, onPick: (Filter) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = false, onClick = onSort,
            label = { Text(if (priority) "↓ Priority" else "↓ Newest") }, border = null,
            colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh))
        Filter.entries.forEach { f ->
            FilterChip(
                selected = f == current, onClick = { onPick(if (f == current) Filter.ALL else f) },
                label = { Text(if (f == Filter.ABOUT) name else f.label) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
                border = null,
            )
        }
    }
}

@Composable
private fun Banner(msg: String) {
    Surface(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(msg, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Empty(filter: Filter) {
    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (filter == Filter.ALL) "All clear" else "Nothing here", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(if (filter == Filter.ALL) "You're up to date with school." else "Nothing matches this filter.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Avatar(url: String?, name: String, sizeDp: Int) {
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun CategoryTag(c: Category, childName: String) {
    val (bg, fg) = categoryColors(c)
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Text(if (c == Category.ABOUT) childName else c.label,
            Modifier.padding(horizontal = 9.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

@Composable
private fun InsightCard(
    ins: Insight, childName: String, isNew: Boolean, pinned: Boolean, done: Set<String>,
    onToggleDone: (String) -> Unit, onOpenMedia: (List<Attachment>, Int) -> Unit,
) {
    val p = ins.post
    var expanded by rememberSaveable(p.id) { mutableStateOf(false) }
    val ctx = LocalContext.current
    val (accent, _) = categoryColors(ins.category)
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Column(Modifier.animateContentSize()) {
            if (ins.category == Category.CRITICAL) Box(Modifier.fillMaxWidth().height(4.dp).background(accent))
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryTag(ins.category, childName)
                ins.reason?.let {
                    Text(it, Modifier.padding(start = 8.dp).weight(1f, fill = false), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                if (pinned) Icon(Icons.Default.Star, "Important", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                if (isNew) Box(Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.avatarUrl, p.sender, 32)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.sender, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(p.context, relative(p.time)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (p.body.isNotBlank()) {
                Text(p.body,
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp).clickable { expanded = !expanded },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = if (expanded) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis)
            } else Spacer(Modifier.height(10.dp))

            ins.events.forEach { e -> EventRow(e) { CalendarLink.open(ctx, e, p) } }
            if (ins.actions.isNotEmpty()) Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                ins.actions.forEach { a -> ActionRow(a, a.id in done, showSource = null) { onToggleDone(a.id) } }
            }
            if (p.attachments.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                MediaBlock(p.attachments, onOpenMedia)
            }
            if (p.likeCount + p.commentCount > 0) {
                Text(listOfNotNull(
                    p.likeCount.takeIf { it > 0 }?.let { "$it like${if (it == 1) "" else "s"}" },
                    p.commentCount.takeIf { it > 0 }?.let { "$it comment${if (it == 1) "" else "s"}" },
                ).joinToString(" · "),
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Spacer(Modifier.height(10.dp))
        }
    }
}

private val monFmt = DateTimeFormatter.ofPattern("MMM")
private val timeOnly = DateTimeFormatter.ofPattern("h:mm a")
private val dowFmt = DateTimeFormatter.ofPattern("EEEE")

fun whenText(e: EventItem): String {
    val t = e.start?.let { s -> s.format(timeOnly).lowercase() + (e.end?.let { "–" + it.format(timeOnly).lowercase() } ?: "") }
    return listOfNotNull(e.date.format(dowFmt), t ?: "All day").joinToString(" · ")
}

@Composable
fun EventRow(e: EventItem, onAdd: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)) {
        Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(e.date.format(monFmt).uppercase(), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary)
                Text("${e.date.dayOfMonth}", style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(whenText(e), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onAdd) {
                Icon(Icons.Default.DateRange, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }
    }
}

private val dueFmt = DateTimeFormatter.ofPattern("EEE d MMM")
fun dueText(d: LocalDate?): String? {
    if (d == null) return null
    val today = LocalDate.now()
    return when {
        d.isBefore(today) -> "was due ${d.format(dueFmt)}"
        d == today -> "due today"
        d == today.plusDays(1) -> "due tomorrow"
        else -> "due ${d.format(dueFmt)}"
    }
}

@Composable
fun ActionRow(a: ActionItem, isDone: Boolean, showSource: String?, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Checkbox(checked = isDone, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f).padding(top = 12.dp, end = 8.dp)) {
            Text(a.text, style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (isDone) TextDecoration.LineThrough else null,
                color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            val due = dueText(a.due)
            val overdue = a.due != null && a.due.isBefore(LocalDate.now()) && !isDone
            Text(listOfNotNull(a.kind.label, due, showSource).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MediaBlock(items: List<Attachment>, onOpen: (List<Attachment>, Int) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MediaTile(items[0], Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(shape)) { onOpen(items, 0) }
        if (items.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val rest = items.drop(1).take(3)
                rest.forEachIndexed { i, a ->
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(shape)) {
                        MediaTile(a, Modifier.fillMaxSize()) { onOpen(items, i + 1) }
                        val extra = items.size - 4
                        if (i == rest.lastIndex && extra > 0) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable { onOpen(items, i + 1) },
                                contentAlignment = Alignment.Center) {
                                Text("+$extra", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
                repeat(3 - rest.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MediaTile(a: Attachment, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        AsyncImage(if (a.isVideo) a.thumbUrl else a.url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (a.isVideo) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.5f)) {
                Icon(Icons.Default.PlayArrow, "Play video", Modifier.padding(10.dp).size(28.dp), tint = Color.White)
            }
        }
    }
}

private val clockFmt = DateTimeFormatter.ofPattern("HH:mm")
private val dayFmt = DateTimeFormatter.ofPattern("d MMM")
fun relative(t: Instant): String {
    val mins = ChronoUnit.MINUTES.between(t, Instant.now())
    val z = t.atZone(ZoneId.systemDefault())
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "${mins}m ago"
        z.toLocalDate() == LocalDate.now() -> "${mins / 60}h ago"
        z.toLocalDate() == LocalDate.now().minusDays(1) -> "yesterday " + z.format(clockFmt)
        else -> z.format(dayFmt)
    }
}

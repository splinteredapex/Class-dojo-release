package com.splinteredapex.calmdojo.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.splinteredapex.calmdojo.Graph
import com.splinteredapex.calmdojo.data.ActionItem
import com.splinteredapex.calmdojo.data.AuthExpiredException
import com.splinteredapex.calmdojo.data.Category
import com.splinteredapex.calmdojo.data.Child
import com.splinteredapex.calmdojo.data.Classifier
import com.splinteredapex.calmdojo.data.EventItem
import com.splinteredapex.calmdojo.data.Insight
import com.splinteredapex.calmdojo.data.Post
import com.splinteredapex.calmdojo.data.UpdateInfo
import com.splinteredapex.calmdojo.data.Updater
import com.splinteredapex.calmdojo.sync.SyncScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class Filter(val label: String) {
    ALL("All"), CRITICAL("Critical"), ABOUT("About"), EVENTS("Events"), INFO("Info"), IMPORTANT("Important"), CLEARED("Cleared")
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Graph.repo
    private val settings = Graph.settings

    var signedIn by mutableStateOf(repo.signedIn); private set
    var children by mutableStateOf(repo.cachedChildren()); private set
    var selectedId by mutableStateOf(settings.selectedChildId); private set
    var insights by mutableStateOf<List<Insight>>(emptyList()); private set
    var refreshing by mutableStateOf(false); private set
    var loadingMore by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var filter by mutableStateOf(Filter.ALL)
    var sortByPriority by mutableStateOf(settings.sortByPriority); private set
    var newSince by mutableStateOf(settings.lastOpened); private set
    var update by mutableStateOf<UpdateInfo?>(null)

    var dismissed by mutableStateOf(settings.dismissed); private set
    var pinned by mutableStateOf(settings.pinned); private set
    var done by mutableStateOf(settings.done); private set

    private var posts: List<Post> = emptyList()
    private var nextUrl: String? = null
    private var loadJob: Job? = null

    val selected: Child? get() = children.firstOrNull { it.id == selectedId } ?: children.firstOrNull()

    private fun setPosts(list: List<Post>) {
        posts = list
        val c = selected
        insights = list.mapNotNull { Classifier.analyze(it, c?.id, c?.firstName) }
    }

    fun postById(id: String): Post? = posts.firstOrNull { it.id == id }

    // ---- feed ----------------------------------------------------------------------------

    val feed: List<Insight>
        get() {
            val base = when (filter) {
                Filter.CLEARED -> insights.filter { it.post.id in dismissed }
                else -> insights.filter { it.post.id !in dismissed }
            }
            val filtered = when (filter) {
                Filter.ALL, Filter.CLEARED -> base
                Filter.CRITICAL -> base.filter { it.category == Category.CRITICAL }
                Filter.ABOUT -> base.filter { it.category == Category.ABOUT || it.post.isAbout(selected?.id) }
                Filter.EVENTS -> base.filter { it.events.isNotEmpty() }
                Filter.INFO -> base.filter { it.category == Category.INFO }
                Filter.IMPORTANT -> base.filter { it.post.id in pinned }
            }
            return if (!sortByPriority) filtered else {
                val cutoff = java.time.Instant.now().minus(java.time.Duration.ofDays(14))
                // Pinned first, then recent items by category, then everything else by time.
                filtered.sortedWith(
                    compareBy<Insight>({ it.post.id !in pinned },
                        { if (it.post.time.isAfter(cutoff)) it.category.rank else 9 })
                        .thenByDescending { it.post.time }
                )
            }
        }

    fun toggleSort() { sortByPriority = !sortByPriority; settings.sortByPriority = sortByPriority }

    fun dismiss(id: String) { dismissed = dismissed + id; pinned = pinned - id; persistCards() }
    fun restore(id: String) { dismissed = dismissed - id; persistCards() }
    fun togglePin(id: String) { pinned = if (id in pinned) pinned - id else pinned + id; dismissed = dismissed - id; persistCards() }
    fun toggleDone(id: String) { done = if (id in done) done - id else done + id; persistCards() }
    private fun persistCards() { settings.dismissed = dismissed; settings.pinned = pinned; settings.done = done }

    // ---- to-do & timeline ------------------------------------------------------------------

    val actions: List<Pair<ActionItem, Insight>>
        get() = insights.flatMap { i -> i.actions.map { it to i } }

    val openActionCount: Int
        get() {
            val today = LocalDate.now()
            return actions.count { (a, _) -> a.id !in done && (a.due == null || !a.due.isBefore(today.minusDays(1))) }
        }

    val events: List<Pair<EventItem, Insight>>
        get() = insights.flatMap { i -> i.events.map { it to i } }.sortedWith(compareBy({ it.first.date }, { it.first.start }))

    // ---- lifecycle ---------------------------------------------------------------------------

    init {
        if (signedIn) {
            setPosts(repo.cachedFeed(selected?.id))
            refresh()
        }
    }

    fun checkForUpdate() {
        viewModelScope.launch { runCatching { Updater.check() }.getOrNull()?.let { update = it } }
    }

    fun markOpened() {
        newSince = settings.lastOpened
        settings.lastOpened = System.currentTimeMillis()
    }

    fun onSignedIn() {
        signedIn = true
        SyncScheduler.schedule(getApplication())
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            refreshing = true; error = null
            try {
                val kids = repo.children()
                if (kids.isNotEmpty()) children = kids
                val page = repo.feed(selected?.id)
                // Pull a second page so the to-do list and timeline have a couple of weeks of context.
                var all = page.posts
                var next = page.nextUrl
                if (next != null) runCatching { repo.feed(selected?.id, next) }.getOrNull()?.let {
                    val known = all.map { p -> p.id }.toHashSet()
                    all = all + it.posts.filter { p -> p.id !in known }; next = it.nextUrl
                }
                setPosts(all)
                nextUrl = next
            } catch (e: AuthExpiredException) {
                signedIn = false
            } catch (e: Exception) {
                error = "Couldn't reach ClassDojo. ${e.message ?: ""}".trim()
            } finally {
                refreshing = false
            }
        }
    }

    fun loadMore() {
        val url = nextUrl ?: return
        if (loadingMore || refreshing) return
        viewModelScope.launch {
            loadingMore = true
            try {
                val page = repo.feed(selected?.id, url)
                val known = posts.map { it.id }.toHashSet()
                setPosts(posts + page.posts.filter { it.id !in known })
                nextUrl = page.nextUrl
            } catch (e: AuthExpiredException) {
                signedIn = false
            } catch (_: Exception) {
                nextUrl = null
            } finally {
                loadingMore = false
            }
        }
    }

    fun selectChild(id: String) {
        if (id == selectedId) return
        selectedId = id
        settings.selectedChildId = id
        setPosts(repo.cachedFeed(id))
        refresh()
    }

    fun signOut() {
        SyncScheduler.cancel(getApplication())
        repo.signOut()
        children = emptyList(); setPosts(emptyList()); selectedId = null
        dismissed = emptySet(); pinned = emptySet(); done = emptySet()
        signedIn = false
    }
}

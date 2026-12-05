package com.splinteredapex.calmdojo.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.splinteredapex.calmdojo.Graph
import com.splinteredapex.calmdojo.data.AuthExpiredException
import com.splinteredapex.calmdojo.data.Delivery
import com.splinteredapex.calmdojo.data.Category
import com.splinteredapex.calmdojo.data.Child
import com.splinteredapex.calmdojo.data.Classifier
import com.splinteredapex.calmdojo.data.Insight
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

object SyncScheduler {
    fun schedule(ctx: Context) {
        val minutes = Graph.settings.syncMinutes.coerceAtLeast(15).toLong()
        val req = PeriodicWorkRequestBuilder<SyncWorker>(minutes, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork("sync")
}

/**
 * Background check. Rules:
 * - First run only records what exists (no notification flood after sign-in).
 * - Each category is Instant, Daily digest or Off.
 * - Instant items arriving in quiet hours are held and delivered as ONE notification after.
 * - At most one instant notification per run; the digest posts once a day at the chosen hour.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val repo = Graph.repo
        val s = Graph.settings
        if (!repo.signedIn) return Result.success()

        try {
            val children = repo.children()
            val fresh = mutableListOf<Insight>()
            val seen = s.seenIds.toMutableSet()
            val targets: List<Child?> = children.ifEmpty { listOf(null) }

            for (child in targets) {
                val page = repo.feed(child?.id)
                for (p in page.posts) {
                    if (!seen.add(p.id)) continue
                    Classifier.analyze(p, child?.id, child?.firstName)?.let { fresh += it }
                }
            }
            val pointLines = mutableListOf<String>()
            for (c in children) {
                val now = c.points ?: continue
                val before = s.lastPoints(c.id)
                if (before != null && now != before) {
                    val d = now - before
                    pointLines += "${c.displayName}: ${if (d > 0) "+$d" else "$d"} point${if (kotlin.math.abs(d) == 1) "" else "s"} (now $now)"
                }
                s.setLastPoints(c.id, now)
            }
            s.seenIds = seen.toList().takeLast(400).toSet()

            if (!s.primed) {
                s.primed = true
            } else {
                route(fresh, pointLines)
            }
            s.authAlerted = false
            s.lastSync = "OK · " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
        } catch (e: AuthExpiredException) {
            if (!s.authAlerted) { Notifier.signInAgain(applicationContext); s.authAlerted = true }
            s.lastSync = "Signed out · " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
            return Result.success()
        } catch (e: Exception) {
            s.lastSync = "Failed (${e.message}) · " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
            return Result.retry()
        }

        maybeDigest()
        return Result.success()
    }

    private fun line(i: Insight): String {
        val p = i.post
        val text = i.actions.firstOrNull()?.let { "${it.kind.label}: ${it.text}" }
            ?: p.body.lineSequence().firstOrNull { it.isNotBlank() }?.take(110)
            ?: if (p.attachments.isNotEmpty()) "shared ${p.attachments.size} photo${if (p.attachments.size == 1) "" else "s"}" else "posted"
        return "${p.sender}: $text"
    }

    private fun calendarFor(list: List<Insight>) =
        list.singleOrNull()?.let { i -> i.events.firstOrNull()?.let { CalendarLink.intent(it, i.post) } }

    private fun route(fresh: List<Insight>, pointLines: List<String>) {
        val s = Graph.settings
        val ctx = applicationContext
        val crit = mutableListOf<Insight>()
        val instant = mutableListOf<Insight>()
        val digest = mutableListOf<String>()

        for (i in fresh.sortedBy { it.post.time }) {
            val pref = when (i.category) {
                Category.CRITICAL -> s.critical
                Category.ABOUT -> s.aboutChild
                Category.EVENT -> s.events
                Category.INFO -> s.classPosts
            }
            when (pref) {
                Delivery.INSTANT -> if (i.category == Category.CRITICAL) crit += i else instant += i
                Delivery.DIGEST -> digest += line(i)
                Delivery.OFF -> {}
            }
        }
        val pointInstant = if (s.points == Delivery.INSTANT) pointLines else emptyList()
        if (s.points == Delivery.DIGEST) digest += pointLines
        if (digest.isNotEmpty()) s.digestQueue = s.digestQueue + digest

        val quiet = inQuietHours()
        if (crit.isNotEmpty()) {
            if (!quiet || s.criticalBreaksQuiet) Notifier.critical(ctx, crit.map(::line), calendarFor(crit))
            else s.heldInstant = s.heldInstant + crit.map { "Important · " + line(it) }
        }

        val lines = instant.map(::line) + pointInstant
        val all = s.heldInstant + lines
        if (all.isEmpty()) return
        if (quiet) {
            s.heldInstant = all
        } else {
            val about = instant.any { it.category == Category.ABOUT } || pointInstant.isNotEmpty() || s.heldInstant.isNotEmpty()
            Notifier.instant(ctx, all, about, if (s.heldInstant.isEmpty()) calendarFor(instant) else null)
            s.heldInstant = emptyList()
        }
    }

    private fun inQuietHours(): Boolean {
        val s = Graph.settings
        val h = LocalDateTime.now().hour
        val a = s.quietStart; val b = s.quietEnd
        return if (a == b) false else if (a < b) h in a until b else h >= a || h < b
    }

    private fun maybeDigest() {
        val s = Graph.settings
        val today = LocalDate.now().toString()
        if (LocalDateTime.now().hour < s.digestHour || s.lastDigestDay == today) return
        val queue = s.digestQueue
        s.lastDigestDay = today
        if (queue.isEmpty()) return
        Notifier.digest(applicationContext, queue)
        s.digestQueue = emptyList()
    }
}

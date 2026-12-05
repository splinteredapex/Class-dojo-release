package com.splinteredapex.calmdojo.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Display order = priority order. */
enum class Category(val label: String, val rank: Int) {
    CRITICAL("Critical", 0), ABOUT("About", 1), EVENT("Event", 2), INFO("Info", 3)
}

enum class ActionKind(val label: String) {
    BRING("Bring"), FORM("Form"), PAY("Pay"), WEAR("Wear"), REPLY("Reply"), TODO("To do")
}

data class EventItem(
    val id: String,
    val postId: String,
    val title: String,
    val date: LocalDate,
    val start: LocalTime?,
    val end: LocalTime?,
)

data class ActionItem(
    val id: String,
    val postId: String,
    val kind: ActionKind,
    val text: String,
    val due: LocalDate?,
)

data class Insight(
    val post: Post,
    val category: Category,
    val reason: String?,
    val events: List<EventItem>,
    val actions: List<ActionItem>,
)

/**
 * On-device, rule-based understanding of a post. No text leaves the phone.
 * Tuned for UK schools: day-first dates, "Friday 12th December", "3.15pm", "non-uniform", "PE kit".
 */
object Classifier {

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    private val promoSender = rx("^classdojo( plus| team)?$")
    private val promoBody = rx("classdojo plus|try (it )?for free|upgrade to plus|\\bdojo plus\\b")

    private val critical = rx(
        "\\b(school (is |will be )?(closed|closing|shut)|closure|closed (today|tomorrow)|cancel+ed|cancellation|postponed|" +
            "urgent|emergency|important|asap|immediately|action required|deadline|last chance|final reminder|" +
            "snow|severe weather|power cut|no water|no heating|lockdown|evacuat\\w*|outbreak|sickness bug|norovirus|" +
            "safeguarding|incident|strike action|no school|early (finish|closure|pick ?up)|late start|change of plan)\\b"
    )
    private val pastTense = rx("\\b(was|were|had|did|thank you|thanks|yesterday|last (week|night|monday|tuesday|wednesday|thursday|friday)|enjoyed|loved)\\b")
    private val obligation = rx("\\b(please|remember|don'?t forget|need(s)? to|must|should|can you|could you|by (mon|tue|wed|thu|fri|sat|sun|the|tomorrow|end)|deadline|due|reminder|required|ask(ing)? (that|for|you))\\b")

    private val kinds = listOf(
        ActionKind.PAY to rx("(£\\s?\\d|\\bpay(ment)?\\b|\\bcost(s)?\\b|\\bdonation\\b|\\bcontribution\\b|\\bparentpay\\b|\\bscopay\\b|\\bfee\\b)"),
        ActionKind.FORM to rx("\\b(form|consent|permission|slip|sign(ed)?|return(ed)?|questionnaire|survey|book (a|your) (slot|appointment)|sign up|register)\\b"),
        ActionKind.BRING to rx("\\b(bring|send (in|them)|pack|named)\\b"),
        ActionKind.WEAR to rx("\\b(wear|non-?uniform|dress(ed)? (up|as)|costume|pe kit|wellies|waterproof|sun ?cream|sun ?hat)\\b"),
        ActionKind.REPLY to rx("\\b(let (me|us) know|please reply|respond|rsvp|confirm)\\b"),
    )

    fun isPromo(p: Post): Boolean =
        promoSender.matches(p.sender.trim()) ||
            (p.context ?: "").contains("from classdojo", true) ||
            (p.type ?: "").let { it.contains("promo", true) || it.contains("marketing", true) || it.contains("upsell", true) } ||
            promoBody.containsMatchIn(p.body)

    fun analyze(p: Post, childId: String?, childFirstName: String?): Insight? {
        if (isPromo(p)) return null
        val zone = ZoneId.systemDefault()
        val base = p.time.atZone(zone).toLocalDate()
        val sentences = splitSentences(p.body)

        val events = mutableListOf<EventItem>()
        val actions = mutableListOf<ActionItem>()
        sentences.forEachIndexed { si, s ->
            val found = DateFinder.find(s, base, allowRelativeDow = !pastTense.containsMatchIn(s))
            found.filter { !it.date.isBefore(base) }.forEach { f ->
                if (events.none { it.date == f.date && it.start == f.start }) {
                    events += EventItem("${p.id}#e${events.size}", p.id, title(s, p), f.date, f.start, f.end)
                }
            }
            val kind = kinds.firstOrNull { (_, r) -> r.containsMatchIn(s) }?.first
            val gated = kind != null && !pastTense.containsMatchIn(s) &&
                (kind == ActionKind.BRING || kind == ActionKind.PAY && s.contains('£') || obligation.containsMatchIn(s))
            if (gated) {
                actions += ActionItem(
                    "${p.id}#a$si", p.id, kind!!, clean(s, 160),
                    found.firstOrNull()?.date
                )
            }
        }
        val fallbackDue = events.firstOrNull()?.date
        val acts = actions.map { if (it.due == null && fallbackDue != null) it.copy(due = fallbackDue) else it }

        val name = childFirstName?.takeIf { it.length > 1 }
        val mentions = name != null && Regex("\\b${Regex.escape(name)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(p.body)
        val about = p.isAbout(childId) || mentions
        val crit = critical.find(p.body)
        val urgentAction = acts.firstOrNull { it.due != null && !it.due.isAfter(base.plusDays(1)) }

        val (cat, reason) = when {
            crit != null -> Category.CRITICAL to "“${crit.value.lowercase()}”"
            urgentAction != null -> Category.CRITICAL to "${urgentAction.kind.label.lowercase()} by ${if (urgentAction.due == base) "today" else "tomorrow"}"
            about -> Category.ABOUT to when {
                p.isPrivate -> "private to you"
                mentions -> "mentions $name"
                else -> "tags $name"
            }
            events.isNotEmpty() -> Category.EVENT to null
            else -> Category.INFO to null
        }
        return Insight(p, cat, reason, events.take(4), acts.take(6))
    }

    private fun splitSentences(body: String): List<String> =
        body.split(Regex("(?<=[.!?])\\s+(?=[A-Z0-9£*•-])|\\n+")).map { it.trim(' ', '•', '-', '*', '\t') }.filter { it.length > 2 }

    private fun clean(s: String, max: Int): String {
        val t = s.replace(Regex("\\s+"), " ").trim()
        return if (t.length <= max) t else t.take(max - 1).trimEnd() + "…"
    }

    private fun title(sentence: String, p: Post): String {
        val first = p.body.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
        // Short first lines are usually headings ("Christmas Jumper Day!"); prefer them.
        return if (first.length in 4..60) clean(first.trimEnd('!', ':', '.'), 70) else clean(sentence, 70)
    }
}

/** Finds dates (and times on the same sentence) in free text, resolving relative to [base]. */
object DateFinder {
    data class Found(val date: LocalDate, val start: LocalTime?, val end: LocalTime?, val at: Int)

    private const val MONTH = "(january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec)\\b\\.?"
    private const val DOW_ANY = "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tues|tue|wed|thurs|thur|thu|fri|sat|sun)"
    private const val DAYNUM = "(\\d{1,2})(?:st|nd|rd|th)?"

    private val dayMonth = Regex("(?:$DOW_ANY,?\\s+)?(?:the\\s+)?$DAYNUM(?:\\s+of)?\\s+$MONTH(?:,?\\s+(\\d{4}))?", RegexOption.IGNORE_CASE)
    private val monthDay = Regex("(?:$DOW_ANY,?\\s+)?$MONTH\\s+$DAYNUM(?:,?\\s+(\\d{4}))?\\b", RegexOption.IGNORE_CASE)
    private val numeric = Regex("\\b(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?\\b|\\b(\\d{1,2})\\.(\\d{1,2})\\.(\\d{2,4})\\b")
    private val relative = Regex("\\b(today|tonight|this (morning|afternoon|evening)|tomorrow)\\b", RegexOption.IGNORE_CASE)
    private val dow = Regex("\\b(?:(this|next|on|every)\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", RegexOption.IGNORE_CASE)

    private val time12 = Regex("\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)", RegexOption.IGNORE_CASE)
    private val time24 = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b")
    private val noon = Regex("\\b(noon|midday|lunchtime)\\b", RegexOption.IGNORE_CASE)

    private val months = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6, "jul" to 7,
        "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )
    private val days = DayOfWeek.entries.associateBy { it.name.lowercase() }

    fun find(s: String, base: LocalDate, allowRelativeDow: Boolean = true): List<Found> {
        val taken = mutableListOf<IntRange>()
        val out = mutableListOf<Found>()
        fun add(r: IntRange, d: LocalDate?) {
            if (d == null || taken.any { it.first <= r.last && r.first <= it.last }) return
            taken += r; out += Found(d, null, null, r.first)
        }
        dayMonth.findAll(s).forEach { m ->
            add(m.range, build(m.groupValues[1].toInt(), month(m.groupValues[2]), m.groupValues[3], base))
        }
        monthDay.findAll(s).forEach { m ->
            add(m.range, build(m.groupValues[2].toInt(), month(m.groupValues[1]), m.groupValues[3], base))
        }
        numeric.findAll(s).forEach { m ->
            val g = m.groupValues
            val (d, mo, y) = if (g[1].isNotEmpty()) Triple(g[1], g[2], g[3]) else Triple(g[4], g[5], g[6])
            add(m.range, build(d.toInt(), mo.toIntOrNull(), y, base))
        }
        relative.findAll(s).forEach { m ->
            add(m.range, if (m.value.lowercase() == "tomorrow") base.plusDays(1) else base)
        }
        if (allowRelativeDow) dow.findAll(s).forEach { m ->
            val day = days[m.groupValues[2].lowercase()] ?: return@forEach
            val d = if (m.groupValues[1].equals("next", true)) base.with(TemporalAdjusters.next(day))
            else base.with(TemporalAdjusters.nextOrSame(day))
            add(m.range, d)
        }
        if (out.isEmpty()) return out

        val times = times(s)
        return out.sortedBy { it.at }.map { f ->
            // Pick the nearest time in the sentence; a second time right after it is the end.
            val t = times.minByOrNull { kotlin.math.abs(it.first - f.at) }
            if (t == null) f else {
                val after = times.firstOrNull { it.first > t.first && it.first - t.first < 16 }
                f.copy(start = t.second, end = after?.second?.takeIf { it.isAfter(t.second) })
            }
        }
    }

    private fun times(s: String): List<Pair<Int, LocalTime>> {
        val list = mutableListOf<Pair<Int, LocalTime>>()
        time12.findAll(s).forEach { m ->
            var h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val pm = m.groupValues[3].lowercase().startsWith("p")
            if (h !in 1..12 || min > 59) return@forEach
            if (pm && h != 12) h += 12
            if (!pm && h == 12) h = 0
            list += m.range.first to LocalTime.of(h, min)
        }
        time24.findAll(s).forEach { m ->
            if (list.none { kotlin.math.abs(it.first - m.range.first) < 3 })
                list += m.range.first to LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        noon.findAll(s).forEach { m -> list += m.range.first to LocalTime.NOON }
        return list.sortedBy { it.first }
    }

    private fun month(name: String): Int? = months[name.lowercase().trimEnd('.').take(3)]

    private fun build(day: Int, month: Int?, year: String, base: LocalDate): LocalDate? {
        if (month == null || month !in 1..12 || day !in 1..31) return null
        val y = year.toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        return runCatching {
            if (y != null) LocalDate.of(y, month, day)
            else LocalDate.of(base.year, month, day).let { if (it.isBefore(base.minusDays(60))) it.plusYears(1) else it }
        }.getOrNull()
    }
}

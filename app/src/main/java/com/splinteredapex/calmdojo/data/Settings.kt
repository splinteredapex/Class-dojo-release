package com.splinteredapex.calmdojo.data

import android.content.Context
import androidx.core.content.edit

enum class Delivery(val label: String) { INSTANT("Instant"), DIGEST("Daily digest"), OFF("Off") }

/** Plain app preferences. Nothing secret lives here (the session is in [CookieVault]). */
class Settings(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun delivery(key: String, def: Delivery) =
        runCatching { Delivery.valueOf(p.getString(key, def.name)!!) }.getOrDefault(def)

    var aboutChild: Delivery
        get() = delivery("aboutChild", Delivery.INSTANT)
        set(v) = p.edit { putString("aboutChild", v.name) }
    var critical: Delivery
        get() = delivery("critical", Delivery.INSTANT)
        set(v) = p.edit { putString("critical", v.name) }
    var events: Delivery
        get() = delivery("events", Delivery.DIGEST)
        set(v) = p.edit { putString("events", v.name) }
    var criticalBreaksQuiet: Boolean
        get() = p.getBoolean("criticalBreaksQuiet", true)
        set(v) = p.edit { putBoolean("criticalBreaksQuiet", v) }

    /** General "info only" posts. */
    var classPosts: Delivery
        get() = delivery("classPosts", Delivery.DIGEST)
        set(v) = p.edit { putString("classPosts", v.name) }
    var points: Delivery
        get() = delivery("points", Delivery.OFF)
        set(v) = p.edit { putString("points", v.name) }

    /** Hour of day (0-23) for the daily digest. */
    var digestHour: Int
        get() = p.getInt("digestHour", 18)
        set(v) = p.edit { putInt("digestHour", v) }
    var quietStart: Int
        get() = p.getInt("quietStart", 20)
        set(v) = p.edit { putInt("quietStart", v) }
    var quietEnd: Int
        get() = p.getInt("quietEnd", 7)
        set(v) = p.edit { putInt("quietEnd", v) }
    var syncMinutes: Int
        get() = p.getInt("syncMinutes", 60)
        set(v) = p.edit { putInt("syncMinutes", v) }

    var parentId: String?
        get() = p.getString("parentId", null)
        set(v) = p.edit { putString("parentId", v) }
    var selectedChildId: String?
        get() = p.getString("selectedChild", null)
        set(v) = p.edit { putString("selectedChild", v) }

    /** Posts newer than this (epoch ms) show a "new" dot in the feed. */
    var lastOpened: Long
        get() = p.getLong("lastOpened", 0L)
        set(v) = p.edit { putLong("lastOpened", v) }

    // ---- sync bookkeeping --------------------------------------------------------------
    var seenIds: Set<String>
        get() = p.getStringSet("seenIds", emptySet()) ?: emptySet()
        set(v) = p.edit { putStringSet("seenIds", v) }
    var primed: Boolean
        get() = p.getBoolean("primed", false)
        set(v) = p.edit { putBoolean("primed", v) }
    var heldInstant: List<String>
        get() = p.getString("heldInstant", "")!!.split('\u001F').filter { it.isNotBlank() }
        set(v) = p.edit { putString("heldInstant", v.takeLast(50).joinToString("\u001F")) }
    var digestQueue: List<String>
        get() = p.getString("digestQueue", "")!!.split('\u001F').filter { it.isNotBlank() }
        set(v) = p.edit { putString("digestQueue", v.takeLast(100).joinToString("\u001F")) }
    var lastDigestDay: String?
        get() = p.getString("lastDigestDay", null)
        set(v) = p.edit { putString("lastDigestDay", v) }
    var authAlerted: Boolean
        get() = p.getBoolean("authAlerted", false)
        set(v) = p.edit { putBoolean("authAlerted", v) }
    var lastSync: String?
        get() = p.getString("lastSync", null)
        set(v) = p.edit { putString("lastSync", v) }

    fun lastPoints(childId: String): Int? =
        if (p.contains("pts_$childId")) p.getInt("pts_$childId", 0) else null
    fun setLastPoints(childId: String, v: Int) = p.edit { putInt("pts_$childId", v) }

    // ---- card state (swipes, ticks) ------------------------------------------------------
    var dismissed: Set<String>
        get() = p.getStringSet("dismissed", emptySet()) ?: emptySet()
        set(v) = p.edit { putStringSet("dismissed", v.toList().takeLast(1000).toSet()) }
    var pinned: Set<String>
        get() = p.getStringSet("pinned", emptySet()) ?: emptySet()
        set(v) = p.edit { putStringSet("pinned", v) }
    var done: Set<String>
        get() = p.getStringSet("done", emptySet()) ?: emptySet()
        set(v) = p.edit { putStringSet("done", v.toList().takeLast(1000).toSet()) }
    var sortByPriority: Boolean
        get() = p.getBoolean("sortByPriority", true)
        set(v) = p.edit { putBoolean("sortByPriority", v) }

    var discovered: Set<String>
        get() = p.getStringSet("discovered", emptySet()) ?: emptySet()
        set(v) = p.edit { putStringSet("discovered", v) }

    fun clearAccount() = p.edit {
        listOf("parentId", "selectedChild", "seenIds", "primed", "heldInstant", "digestQueue",
            "lastDigestDay", "authAlerted", "lastSync", "lastOpened", "dismissed", "pinned", "done").forEach { remove(it) }
        p.all.keys.filter { it.startsWith("pts_") }.forEach { remove(it) }
    }
}

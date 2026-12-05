package com.splinteredapex.calmdojo.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder

class Repository(
    private val context: Context,
    private val api: DojoApi,
    val vault: CookieVault,
    val settings: Settings,
) {
    private val base = DojoApi.BASE

    val signedIn get() = vault.hasSession

    fun feedUrl(childId: String?) =
        "$base/api/storyFeed?withStudentCommentsAndLikes=true&withArchived=false" +
            (childId?.let { "&studentId=" + URLEncoder.encode(it, "UTF-8") } ?: "")

    /** Resolve the parent id: captured at login, else ask the session endpoints. */
    suspend fun parentId(): String? {
        settings.parentId?.let { return it }
        for (path in listOf("/api/session", "/api/dojoSession")) {
            val id = runCatching { Parse.parentId(api.get(base + path)) }
                .onFailure { if (it is AuthExpiredException) throw it }
                .getOrNull()
            if (id != null) { settings.parentId = id; return id }
        }
        return null
    }

    suspend fun children(): List<Child> {
        val pid = parentId() ?: return cachedChildren()
        val json = api.get("$base/api/parent/$pid/student")
        cache("children.json", json.toString())
        return Parse.children(json)
    }

    fun cachedChildren(): List<Child> =
        read("children.json")?.let { runCatching { Parse.children(DojoApi.json.parseToJsonElement(it)) }.getOrNull() }
            ?: emptyList()

    suspend fun feed(childId: String?, url: String? = null): FeedPage {
        val u = url ?: feedUrl(childId)
        val json = api.get(u)
        if (url == null) cache("feed_${childId ?: "all"}.json", json.toString())
        return Parse.feed(json, u)
    }

    fun cachedFeed(childId: String?): List<Post> =
        read("feed_${childId ?: "all"}.json")?.let {
            runCatching { Parse.feed(DojoApi.json.parseToJsonElement(it), "").posts }.getOrNull()
        } ?: emptyList()

    /** Raw JSON for diagnostics. */
    suspend fun raw(url: String): String = api.get(url).toString()

    fun recordDiscovered(paths: Collection<String>) {
        if (paths.isEmpty()) return
        settings.discovered = (settings.discovered + paths).toSortedSet().take(150).toSet()
    }

    fun signOut() {
        vault.clear()
        settings.clearAccount()
        context.filesDir.listFiles()?.filter { it.name.endsWith(".json") }?.forEach { it.delete() }
    }

    private fun cache(name: String, body: String) = runCatching { File(context.filesDir, name).writeText(body) }
    private fun read(name: String): String? = File(context.filesDir, name).takeIf { it.exists() }?.readText()

    suspend fun download(url: String): ByteArray = withContext(Dispatchers.IO) {
        api.client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            r.body!!.bytes()
        }
    }
}

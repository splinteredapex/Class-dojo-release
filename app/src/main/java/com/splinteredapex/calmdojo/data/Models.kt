package com.splinteredapex.calmdojo.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.time.Instant

data class Child(
    val id: String,
    val firstName: String,
    val lastName: String,
    val points: Int?,
    val avatarUrl: String?,
) {
    val displayName get() = firstName.ifBlank { "Your child" }
}

data class Attachment(val url: String, val thumbUrl: String?, val isVideo: Boolean)

data class Post(
    val id: String,
    val time: Instant,
    val sender: String,
    val context: String?,
    val avatarUrl: String?,
    val body: String,
    val isPrivate: Boolean,
    val attachments: List<Attachment>,
    val likeCount: Int,
    val commentCount: Int,
    val type: String?,
    val taggedIds: Set<String>,
) {
    fun isAbout(childId: String?) = isPrivate || (childId != null && childId in taggedIds)
    val photos get() = attachments.filter { !it.isVideo }
}

data class FeedPage(val posts: List<Post>, val nextUrl: String?)

// ---- loose JSON helpers -------------------------------------------------------------------

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arr(): JsonArray? = this as? JsonArray
internal fun JsonObject?.str(vararg keys: String): String? {
    if (this == null) return null
    for (k in keys) (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
    return null
}
internal fun JsonObject?.int(vararg keys: String): Int? {
    if (this == null) return null
    for (k in keys) (this[k] as? JsonPrimitive)?.let { p -> p.intOrNull ?: p.contentOrNull?.toDoubleOrNull()?.toInt() }?.let { return it }
    return null
}
internal fun JsonObject?.bool(key: String): Boolean? = (this?.get(key) as? JsonPrimitive)?.booleanOrNull

// ---- parsers ------------------------------------------------------------------------------

object Parse {

    fun children(root: JsonElement): List<Child> {
        val items = root.obj()?.get("_items").arr() ?: root.arr() ?: return emptyList()
        return items.mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val id = o.str("_id", "id") ?: return@mapNotNull null
            Child(
                id = id,
                firstName = o.str("firstName").orEmpty(),
                lastName = o.str("lastName").orEmpty(),
                points = o.int("currentPoints", "points", "totalPoints"),
                avatarUrl = o.str("avatarURL", "avatarUrl", "avatar", "headerAvatarURL"),
            )
        }
    }

    fun feed(root: JsonElement, requestedUrl: String): FeedPage {
        val o = root.obj()
        val items = o?.get("_items").arr() ?: JsonArray(emptyList())
        val posts = items.mapNotNull { post(it) }
        val links = o?.get("_links").obj()
        val next = links?.get("next").obj().str("href") ?: links?.get("prev").obj().str("href")
        return FeedPage(posts, next?.takeIf { it != requestedUrl && posts.isNotEmpty() })
    }

    private fun post(e: JsonElement): Post? {
        val o = e.obj() ?: return null
        val id = o.str("_id", "id") ?: return null
        val time = o.str("time", "createdAt")?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: return null
        val contents = o["contents"].obj()
        val attachments = contents?.get("attachments").arr().orEmpty().mapNotNull { a ->
            val ao = a.obj() ?: return@mapNotNull null
            val path = ao.str("path", "url") ?: return@mapNotNull null
            val ct = (ao.str("contentType", "type") ?: "").lowercase()
            val isVideo = ct.contains("video") || path.substringBefore('?').let {
                it.endsWith(".mp4", true) || it.endsWith(".mov", true) || it.endsWith(".m3u8", true)
            }
            if (ct.contains("pdf") || ct.contains("file")) null
            else Attachment(path, ao.str("thumbnailPath", "thumbnailURL"), isVideo)
        }
        val tags = o["tags"].arr().orEmpty().mapNotNull { it.obj().str("_id") }.toSet()
        val senderObj = o["sender"].obj()
        return Post(
            id = id,
            time = time,
            sender = o.str("senderName") ?: senderObj.str("name", "displayName") ?: "School",
            context = o.str("headerSubtext", "className"),
            avatarUrl = o.str("headerAvatarURL", "senderAvatarURL"),
            body = (contents.str("body", "text") ?: "").trim(),
            isPrivate = o.bool("private") == true,
            attachments = attachments,
            likeCount = o.int("likeCount") ?: 0,
            commentCount = o.int("commentCount") ?: 0,
            type = o.str("type"),
            taggedIds = tags,
        )
    }

    private val hexId = Regex("^[0-9a-f]{24}$")

    /** Best effort: find the parent id in a session-style response. */
    fun parentId(root: JsonElement): String? {
        val o = root.obj() ?: return null
        o["parent"].obj().str("_id", "id")?.let { return it }
        for (k in listOf("user", "session", "entity")) {
            val u = o[k].obj() ?: continue
            if ((u.str("type", "role") ?: "").contains("parent", true)) u.str("_id", "id")?.let { return it }
            u["parent"].obj().str("_id", "id")?.let { return it }
        }
        o["parents"].arr()?.firstOrNull().obj().str("_id")?.let { return it }
        return o.str("parentId")?.takeIf { hexId.matches(it) }
    }
}

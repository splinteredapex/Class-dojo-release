package com.splinteredapex.calmdojo.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.core.content.FileProvider
import com.splinteredapex.calmdojo.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val mandatory: Boolean,
)

/**
 * Self-updater backed by GitHub Releases on the public release repo.
 * Release tag must end in the build number, e.g. `v1.0.42`; the first `.apk` asset is used.
 * Put `[mandatory]` anywhere in the release notes to remove the "Later" option.
 */
object Updater {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.github.com/repos/${BuildConfig.RELEASE_REPO}/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "CalmDojo-Updater")
            .build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@withContext null
            val o = DojoApi.json.parseToJsonElement(r.body?.string().orEmpty()).obj() ?: return@withContext null
            val tag = o.str("tag_name") ?: return@withContext null
            val code = Regex("(\\d+)$").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext null
            if (code <= BuildConfig.VERSION_CODE) return@withContext null
            val apk = o["assets"].arr().orEmpty().mapNotNull { it.obj() }
                .firstOrNull { (it.str("name") ?: "").endsWith(".apk", true) }
                ?.str("browser_download_url") ?: return@withContext null
            val notes = (o.str("body") ?: "").replace("[mandatory]", "", ignoreCase = true).trim()
            UpdateInfo(
                versionCode = code,
                versionName = tag.removePrefix("v"),
                notes = notes.ifBlank { "Bug fixes and improvements." },
                apkUrl = apk,
                mandatory = (o.str("body") ?: "").contains("[mandatory]", ignoreCase = true),
            )
        }
    }

    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val out = File(dir, "calmdojo-${info.versionCode}.apk")
            http.newCall(Request.Builder().url(info.apkUrl).header("User-Agent", "CalmDojo-Updater").build())
                .execute().use { r ->
                    if (!r.isSuccessful) throw IOException("Download failed (HTTP ${r.code})")
                    val body = r.body ?: throw IOException("Empty download")
                    val total = body.contentLength().toFloat()
                    body.byteStream().use { input ->
                        out.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                done += n
                                if (total > 0) onProgress(done / total)
                            }
                        }
                    }
                }
            out
        }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) = ctx.startActivity(
        Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

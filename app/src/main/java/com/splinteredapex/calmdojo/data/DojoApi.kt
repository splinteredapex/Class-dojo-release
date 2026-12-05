package com.splinteredapex.calmdojo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class AuthExpiredException : IOException("ClassDojo session expired")

/**
 * Thin client over the private endpoints used by home.classdojo.com.
 * Everything is parsed as loose JSON so small schema changes don't crash the app.
 */
class DojoApi(private val vault: CookieVault) {

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val isDojo = req.url.host.endsWith("classdojo.com")
            val b = req.newBuilder().header("User-Agent", USER_AGENT)
            if (isDojo) vault.cookieHeader()?.let { b.header("Cookie", it) }
            val resp = chain.proceed(b.build())
            if (isDojo) vault.merge(resp.headers("Set-Cookie"))
            resp
        }
        .build()

    suspend fun get(url: String): JsonElement = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("X-Requested-With", "XMLHttpRequest")
            .build()
        client.newCall(request).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw AuthExpiredException()
            if (!r.isSuccessful) throw IOException("ClassDojo returned HTTP ${r.code}")
            val body = r.body?.string().orEmpty()
            val type = r.header("Content-Type").orEmpty()
            if (!type.contains("json") && body.trimStart().startsWith("<")) throw AuthExpiredException()
            json.parseToJsonElement(body)
        }
    }

    companion object {
        const val BASE = "https://home.classdojo.com"
        const val LOGIN_URL = "$BASE/#/login"
        /** Desktop UA: the mobile site nags to install the official app instead of logging in. */
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}

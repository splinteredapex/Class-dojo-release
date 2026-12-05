package com.splinteredapex.calmdojo.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Holds the ClassDojo session cookies, encrypted at rest with an AES-256-GCM key that lives
 * in the Android Keystore (hardware-backed where available) and never leaves it.
 * No password is ever stored.
 */
class CookieVault(context: Context) {

    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)
    private val lock = Any()
    private var cache: MutableMap<String, String>? = null

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    private fun decrypt(blob: String): String? = try {
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    private fun load(): MutableMap<String, String> {
        cache?.let { return it }
        val map = mutableMapOf<String, String>()
        prefs.getString(KEY, null)?.let(::decrypt)?.let { map.putAll(parseHeader(it)) }
        cache = map
        return map
    }

    private fun save(map: Map<String, String>) {
        val header = map.entries.joinToString("; ") { "${it.key}=${it.value}" }
        prefs.edit().putString(KEY, if (header.isEmpty()) null else encrypt(header)).apply()
    }

    val hasSession: Boolean get() = synchronized(lock) { load().isNotEmpty() }

    fun cookieHeader(): String? = synchronized(lock) {
        load().takeIf { it.isNotEmpty() }?.entries?.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun cookies(): Map<String, String> = synchronized(lock) { load().toMap() }

    /** Replace everything with a `name=value; name2=value2` header string (from WebView). */
    fun replaceAll(header: String) = synchronized(lock) {
        val map = parseHeader(header).toMutableMap()
        cache = map
        save(map)
    }

    /** Apply rolling `Set-Cookie` headers from API responses so the session stays fresh. */
    fun merge(setCookies: List<String>) {
        if (setCookies.isEmpty()) return
        synchronized(lock) {
            val map = load()
            var changed = false
            for (sc in setCookies) {
                val first = sc.substringBefore(';')
                val name = first.substringBefore('=').trim()
                val value = first.substringAfter('=', "").trim()
                if (name.isEmpty()) continue
                val attrs = sc.lowercase()
                val expired = value.isEmpty() || attrs.contains("max-age=0") ||
                    attrs.contains("expires=thu, 01 jan 1970")
                if (expired) {
                    if (map.remove(name) != null) changed = true
                } else if (map[name] != value) {
                    map[name] = value; changed = true
                }
            }
            if (changed) save(map)
        }
    }

    fun clear() = synchronized(lock) {
        cache = mutableMapOf()
        prefs.edit().clear().apply()
    }

    private fun parseHeader(h: String): Map<String, String> =
        h.split(";").mapNotNull { part ->
            val p = part.trim()
            val i = p.indexOf('=')
            if (i <= 0) null else p.substring(0, i) to p.substring(i + 1)
        }.toMap()

    private companion object {
        const val ALIAS = "calmdojo_session_key"
        const val KEY = "cookies"
    }
}

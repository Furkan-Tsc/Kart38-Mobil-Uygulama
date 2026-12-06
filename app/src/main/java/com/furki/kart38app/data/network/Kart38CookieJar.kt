package com.furki.kart38app.data.network

import com.furki.kart38app.data.local.CryptoPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Persistent OkHttp CookieJar backed by [CryptoPreferences] for 100% native HTTP sessions without WebView.
 */
class Kart38CookieJar(
    private val cryptoPrefs: CryptoPreferences,
) : CookieJar {

    @Serializable
    private data class StoredCookie(
        val name: String,
        val value: String,
        val expiresAt: Long,
        val domain: String,
        val path: String,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
        val persistent: Boolean,
    ) {
        fun toOkHttpCookie(): Cookie {
            val builder = Cookie.Builder()
                .name(name)
                .value(value)
                .path(path)
                .expiresAt(expiresAt)
            if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
            if (secure) builder.secure()
            if (httpOnly) builder.httpOnly()
            return builder.build()
        }

        companion object {
            fun from(cookie: Cookie): StoredCookie = StoredCookie(
                name = cookie.name,
                value = cookie.value,
                expiresAt = cookie.expiresAt,
                domain = cookie.domain,
                path = cookie.path,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.hostOnly,
                persistent = cookie.persistent,
            )
        }
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val cookieStore = linkedMapOf<String, Cookie>()

    init {
        loadFromPrefs()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            for (cookie in cookies) {
                val key = cookieKey(cookie)
                if (cookie.expiresAt < now || cookie.value.isEmpty() && cookie.expiresAt <= now) {
                    cookieStore.remove(key)
                } else {
                    cookieStore[key] = cookie
                }
            }
            persistToPrefs()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val expiredKeys = cookieStore.entries
                .filter { it.value.persistent && it.value.expiresAt < now }
                .map { it.key }
            if (expiredKeys.isNotEmpty()) {
                expiredKeys.forEach { cookieStore.remove(it) }
                persistToPrefs()
            }
            return cookieStore.values.filter { it.matches(url) }
        }
    }

    fun hasSessionCookies(): Boolean {
        val baseUrl = BASE_URL.toHttpUrlOrNull() ?: return false
        return loadForRequest(baseUrl).isNotEmpty()
    }

    fun clearAll() {
        synchronized(lock) {
            cookieStore.clear()
            cryptoPrefs.remove(CryptoPreferences.KEY_COOKIES_JSON)
        }
    }

    private fun loadFromPrefs() {
        val raw = cryptoPrefs.getString(CryptoPreferences.KEY_COOKIES_JSON) ?: return
        val list = runCatching { json.decodeFromString<List<StoredCookie>>(raw) }.getOrNull() ?: return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            list.forEach { stored ->
                if (!stored.persistent || stored.expiresAt >= now) {
                    val cookie = stored.toOkHttpCookie()
                    cookieStore[cookieKey(cookie)] = cookie
                }
            }
        }
    }

    private fun persistToPrefs() {
        val serialized = runCatching {
            val list = cookieStore.values.map { StoredCookie.from(it) }
            json.encodeToString(list)
        }.getOrNull()
        cryptoPrefs.putString(CryptoPreferences.KEY_COOKIES_JSON, serialized)
    }

    private fun cookieKey(cookie: Cookie): String = "${cookie.domain}|${cookie.path}|${cookie.name}"

    companion object {
        const val BASE_URL = "https://kart38.com"
    }
}

package com.scamsense.app.guard

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection

/**
 * Asks OnTumMai's link checker (the server behind ontummai.pncs.space/check) about one link:
 * Google Safe Browsing, the URLhaus list, the domain's age and the link's shape. Only the link is
 * sent, cut to scheme://host/path (the part after "?" and "#", where personal tokens are, stays on
 * the phone); never the message around it. The server keeps nothing.
 *
 * On by default with the "check links online too" setting; the on-device check always runs first
 * and stands alone when the phone is offline or the server is slow.
 */
object OnlineLinkCheck {

    const val ENDPOINT = "https://ontummai-check.onrender.com/check/url"

    data class Answer(
        /** dangerous | suspicious | unknown | no_known_risk */
        val verdict: String,
        /** Plain-Thai reasons from the server (risk evidence titles), for the warning. */
        val reasons: List<String>,
    ) {
        val dangerous get() = verdict == "dangerous"
        val suspicious get() = verdict == "suspicious"
    }

    private class Cached(val answer: Answer, val at: Long)
    private val cache = ConcurrentHashMap<String, Cached>()
    private const val CACHE_MS = 60 * 60_000L
    private val json = Json { ignoreUnknownKeys = true }

    /** scheme://host[:port]/path of [url], or null when it is not a web link. */
    fun shareable(url: String): String? {
        val t = url.trim()
        // mailto:, tel: and the like are not web links.
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(?!//)").containsMatchIn(t) && !Regex("^[^:/]+:\\d").containsMatchIn(t)) return null
        val withScheme = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(t)) t else "https://$t"
        val u = runCatching { URI(withScheme.replace(" ", "%20")) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: return null
        if (u.rawUserInfo != null) return null
        val host = u.host?.lowercase()?.takeIf { '.' in it } ?: return null
        val port = if (u.port > 0) ":${u.port}" else ""
        val path = u.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        return "$scheme://$host$port$path"
    }

    /** The server's JSON answer, or null when it is not one. */
    fun parse(body: String): Answer? = runCatching {
        val o = json.parseToJsonElement(body) as JsonObject
        val verdict = (o["verdict"] as? JsonPrimitive)?.content ?: return null
        val reasons = (o["evidence"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .filter { (it["kind"] as? JsonPrimitive)?.content == "risk" }
            .mapNotNull { (it["title"] as? JsonPrimitive)?.content }
        Answer(verdict, reasons.distinct())
    }.getOrNull()

    /**
     * The server's answer about [url], or null (offline, slow, refused). [timeoutMs] bounds the
     * whole wait: short when a tapped link is waiting, long in the background (the free server
     * sleeps when idle and takes up to a minute to wake).
     */
    suspend fun check(url: String, timeoutMs: Int, now: Long = System.currentTimeMillis()): Answer? {
        val link = shareable(url) ?: return null
        cache[link]?.takeIf { now - it.at < CACHE_MS }?.let { return it.answer }
        // The request runs on by itself: a link that waits only a few seconds still wakes the server
        // and fills the cache for the next time.
        val job = io.async {
            post(link, maxOf(timeoutMs, BACKGROUND_READ_MS))?.also { a ->
                cache[link] = Cached(a, now)
                if (cache.size > 300) cache.entries.removeIf { now - it.value.at >= CACHE_MS }
            }
        }
        return withTimeoutOrNull(timeoutMs.toLong()) { job.await() }
    }

    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val BACKGROUND_READ_MS = 70_000

    private fun post(link: String, timeoutMs: Int): Answer? {
        var conn: HttpsURLConnection? = null
        return try {
            conn = (URL(ENDPOINT).openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(buildJsonObject { put("url", link) }.toString().toByteArray(Charsets.UTF_8)) }
            }
            if (conn.responseCode != 200) return null
            parse(conn.inputStream.use { it.readBytes().take(256 * 1024).toByteArray().decodeToString() })
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

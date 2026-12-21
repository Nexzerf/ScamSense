package com.scamsense.checkapi

import com.scamsense.core.engine.KnowledgeBase
import java.net.ProxySelector
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

/**
 * Where a short link really goes. Only the known short-link services (the app's own list) are asked,
 * one redirect step at a time and without following it: the destination itself is never contacted
 * from this server. Each step's Location (or an HTML meta refresh) is read; when it points somewhere
 * that is not a short-link service, that is the destination.
 */
class ShortLinks(
    /** One request without following redirects: status, Location header, and the start of the body. */
    private val get: (URI) -> Triple<Int, String?, String> = ::httpGet,
    private val clock: () -> Instant = Instant::now,
) {
    data class Expanded(val finalUrl: String, val hops: List<String>)

    private val cache = object : LinkedHashMap<String, Pair<Expanded?, Instant>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Expanded?, Instant>>) = size > 2000
    }

    fun isShortener(link: ParsedLink): Boolean =
        link.asciiHost in KnowledgeBase.urlShorteners || link.registrableDomain in KnowledgeBase.urlShorteners

    /** null: not a known short link, or it could not be followed (unknown code, error, loop, too many steps). */
    fun expand(link: ParsedLink): Expanded? {
        if (!isShortener(link)) return null
        val start = "${link.scheme}://${link.asciiHost}${link.port?.let { ":$it" } ?: ""}${link.rest.substringBefore('#').ifEmpty { "/" }}"
        synchronized(cache) { cache[start]?.takeIf { it.second.isAfter(clock()) }?.let { return it.first } }
        val result = follow(start)
        synchronized(cache) { cache[start] = result to clock().plus(if (result != null) Duration.ofHours(6) else Duration.ofMinutes(10)) }
        return result
    }

    private fun follow(start: String): Expanded? {
        val hops = ArrayList<String>()
        var current = start
        repeat(MAX_HOPS) {
            val uri = runCatching { URI(current) }.getOrNull() ?: return null
            val (status, location, body) = runCatching { get(uri) }.getOrNull() ?: return null
            val next = when {
                status in 300..399 && location != null -> location
                status == 200 -> metaRefresh(body) ?: return null
                else -> return null
            }
            val resolved = runCatching { uri.resolve(next.trim()).toString() }.getOrNull() ?: return null
            if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) return null
            if (resolved in hops || resolved == start) return null
            hops += resolved
            val p = (UrlInput.parse(resolved) as? LinkInput.Ok)?.link ?: return null
            if (!isShortener(p)) return Expanded(resolved, hops)
            current = resolved
        }
        return null
    }

    companion object {
        const val MAX_HOPS = 4
        private val META = Regex("""<meta[^>]+http-equiv\s*=\s*["']?refresh["']?[^>]*content\s*=\s*["'][^"']*url\s*=\s*([^"'>\s]+)""", RegexOption.IGNORE_CASE)

        fun metaRefresh(html: String): String? = META.find(html)?.groupValues?.get(1)

        private val client: HttpClient = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
            .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(4)).build()

        fun httpGet(uri: URI): Triple<Int, String?, String> {
            val req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                .header("User-Agent", "Mozilla/5.0 (compatible; OnTumMai-link-check/1)")
                .header("Accept", "text/html,*/*").GET().build()
            val res = client.send(req, HttpResponse.BodyHandlers.ofInputStream())
            val body = res.body().use { it.readNBytes(64 * 1024) }.decodeToString()
            return Triple(res.statusCode(), res.headers().firstValue("location").orElse(null), body)
        }
    }
}

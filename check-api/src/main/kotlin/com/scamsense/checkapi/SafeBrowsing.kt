package com.scamsense.checkapi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.ProxySelector
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Google Safe Browsing v5, by hash prefix (hashes:search). The link itself is never sent: it is
 * canonicalized and split into the host/path expressions the protocol defines, each is hashed with
 * SHA-256, and only the first 4 bytes of each hash go to Google. Google answers with every full hash
 * on its lists that starts with one of those prefixes, and the match is made here.
 *
 * The free key is for non-commercial use. Answers are cached for the time Google gives.
 */
class SafeBrowsing(
    private val key: String,
    private val http: Get = Get.Real,
    private val clock: () -> Instant = Instant::now,
) {
    fun interface Get {
        /** GET; status and body. */
        fun get(uri: URI): Pair<Int, ByteArray>

        object Real : Get {
            private val client = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
                .connectTimeout(Duration.ofSeconds(5)).build()

            override fun get(uri: URI): Pair<Int, ByteArray> {
                val req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8))
                    .header("Accept", "application/json").header("User-Agent", "OnTumMai-check-api/1").GET().build()
                val res = client.send(req, HttpResponse.BodyHandlers.ofInputStream())
                return res.statusCode() to res.body().use { it.readNBytes(1 shl 20) }
            }
        }
    }

    enum class Threat { SOCIAL_ENGINEERING, MALWARE, UNWANTED_SOFTWARE, POTENTIALLY_HARMFUL_APPLICATION }

    sealed interface Result {
        /** Checked; the threats found (empty: not on Google's lists). */
        data class Checked(val threats: Set<Threat>) : Result
        data class Unavailable(val why: String) : Result
    }

    private class Cached(val fullHashes: Map<String, Set<Threat>>, val until: Instant)
    private val cache = ConcurrentHashMap<String, Cached>()

    fun check(asciiHost: String, rest: String): Result {
        val expressions = expressions(asciiHost, rest)
        if (expressions.isEmpty()) return Result.Unavailable("no expressions")
        val full = expressions.associateWith { sha256(it) }
        val prefixes = full.values.map { b64(it.copyOf(4)) }.distinct()
        val now = clock()
        val missing = prefixes.filter { p -> cache[p]?.let { it.until.isAfter(now) } != true }
        if (missing.isNotEmpty()) {
            val q = missing.joinToString("&") { "hashPrefixes=" + URLEncoder.encode(it, Charsets.UTF_8) }
            // Without alt=json the answer is protobuf.
            val uri = URI.create("$BASE?$q&alt=json&key=${URLEncoder.encode(key, Charsets.UTF_8)}")
            val (status, body) = runCatching { http.get(uri) }.getOrElse {
                println("check-api: safe browsing error ${it.javaClass.simpleName}")
                return Result.Unavailable(it.javaClass.simpleName)
            }
            if (status != 200) {
                println("check-api: safe browsing status=$status ${errorText(body)}")
                return Result.Unavailable("status $status")
            }
            val o = runCatching { json.parseToJsonElement(body.decodeToString()) as JsonObject }.getOrNull()
                ?: run { println("check-api: safe browsing answer unreadable (${body.size} bytes)"); return Result.Unavailable("unreadable answer") }
            val found = HashMap<String, Set<Threat>>()
            for (fh in (o["fullHashes"] as? JsonArray).orEmpty()) {
                val e = fh as? JsonObject ?: continue
                val hash = (e["fullHash"] as? JsonPrimitive)?.content ?: continue
                val threats = (e["fullHashDetails"] as? JsonArray).orEmpty().mapNotNull { d ->
                    ((d as? JsonObject)?.get("threatType") as? JsonPrimitive)?.content?.let { t -> Threat.entries.firstOrNull { it.name == t } }
                }.toSet()
                found[normB64(hash)] = threats
            }
            val ttl = (o["cacheDuration"] as? JsonPrimitive)?.content?.removeSuffix("s")?.toDoubleOrNull()
                ?.let { Duration.ofMillis((it * 1000).toLong()) } ?: Duration.ofMinutes(5)
            val until = now.plus(ttl.coerceIn(Duration.ofMinutes(1), Duration.ofHours(6)))
            for (p in missing) cache[p] = Cached(found.filterKeys { decode(it).copyOf(4).contentEquals(decode(p)) }, until)
            if (cache.size > MAX_CACHE) cache.entries.removeIf { !it.value.until.isAfter(now) }
        }
        val threats = full.values.flatMap { h -> cache[b64(h.copyOf(4))]?.fullHashes?.get(b64(h)).orEmpty() }.toSet()
        return Result.Checked(threats)
    }

    companion object {
        const val BASE = "https://safebrowsing.googleapis.com/v5/hashes:search"
        private const val MAX_CACHE = 20_000
        private val json = Json { ignoreUnknownKeys = true }

        private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
        private fun decode(s: String) = runCatching { Base64.getDecoder().decode(s) }.getOrElse { Base64.getUrlDecoder().decode(s) }
        /** Google may answer in base64url; keys here are standard base64. */
        private fun normB64(s: String) = b64(decode(s))

        private fun errorText(body: ByteArray): String = runCatching {
            val e = (json.parseToJsonElement(body.decodeToString()) as JsonObject)["error"] as JsonObject
            "${(e["status"] as? JsonPrimitive)?.content}: ${(e["message"] as? JsonPrimitive)?.content}".take(200)
        }.getOrDefault("")

        /**
         * The host/path expressions to look up, per the Safe Browsing URL rules: the exact host and up to
         * four suffixes of its last five labels (not the TLD alone; an IP address only as is), times the
         * exact path with and without its query, and up to four path prefixes from the root.
         */
        fun expressions(asciiHost: String, rest: String): List<String> {
            val host = canonicalHost(asciiHost) ?: return emptyList()
            val (path, query) = canonicalPath(rest)
            val hosts = if (isIp(host)) listOf(host) else {
                val tail = host.split('.').takeLast(5)
                (listOf(host) + (0 until tail.size - 1).map { tail.drop(it).joinToString(".") }).distinct()
            }
            val dirs = path.split('/').filter { it.isNotEmpty() }.let { if (path.endsWith("/")) it else it.dropLast(1) }
            val prefixes = (0..minOf(dirs.size, 3)).map { n -> "/" + dirs.take(n).joinToString("") { "$it/" } }
            val paths = (listOfNotNull(query?.let { "$path?$it" }, path) + prefixes).distinct()
            return hosts.flatMap { h -> paths.map { "$h$it" } }.distinct()
        }

        private fun unescapeAll(s: String): String {
            var cur = s
            repeat(10) {
                val next = PCT.replace(cur) { m -> m.value.substring(1).toInt(16).toChar().toString() }
                if (next == cur) return cur
                cur = next
            }
            return cur
        }

        private fun escape(s: String): String = buildString {
            for (ch in s) {
                val c = ch.code
                if (c <= 0x20 || c >= 0x7f || ch == '#' || ch == '%') {
                    if (c > 0xff) for (b in ch.toString().toByteArray(Charsets.UTF_8)) append("%%%02X".format(b.toInt() and 0xff))
                    else append("%%%02X".format(c))
                } else append(ch)
            }
        }

        fun canonicalHost(h: String): String? {
            val host = unescapeAll(h).lowercase().trim('.').replace(Regex("\\.{2,}"), ".")
                .removePrefix("[").removeSuffix("]")
            if (host.isEmpty()) return null
            return escape(host)
        }

        /** Path (resolved, single slashes, escaped) and query (or null), from "path?query#fragment". */
        fun canonicalPath(rest: String): Pair<String, String?> {
            val noFrag = rest.replace(Regex("[\t\r\n]"), "").substringBefore('#')
            val rawPath = noFrag.substringBefore('?').ifEmpty { "/" }
            val query = if ('?' in noFrag) noFrag.substringAfter('?') else null
            val p = unescapeAll(if (rawPath.startsWith("/")) rawPath else "/$rawPath")
            val out = ArrayList<String>()
            val segs = p.split('/')
            for ((i, s) in segs.withIndex()) {
                when (s) {
                    "", "." -> if (i == segs.size - 1) out += ""
                    ".." -> { if (out.isNotEmpty()) out.removeAt(out.size - 1); if (i == segs.size - 1) out += "" }
                    else -> out += s
                }
            }
            val path = "/" + out.joinToString("/").replace(Regex("/{2,}"), "/")
            return escape(path) to query?.let { escape(unescapeAll(it)) }
        }

        private fun isIp(h: String) = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(h) || ':' in h
        private val PCT = Regex("%[0-9a-fA-F]{2}")
    }
}

package com.scamsense.checkapi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.ProxySelector
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * When a domain was registered, from its registry's RDAP service (the registries' own public lookup;
 * free, no key). Only the registrable domain (e.g. "example.co.th") is sent, never the link or the
 * message. A brand-new domain is one of the strongest signs of a scam site; an old one is not proof
 * of anything on its own.
 *
 * Which server answers for which top-level domain comes from IANA's RDAP bootstrap file
 * (https://data.iana.org/rdap/dns.json): a copy ships in resources and is refreshed once a day.
 */
class DomainAge(
    @Volatile private var servers: Map<String, String> = parseBootstrap(bundledBootstrap()),
    private val get: (URI) -> Pair<Int, String> = ::httpGet,
    private val clock: () -> Instant = Instant::now,
) {
    sealed interface Result {
        data class Registered(val created: Instant) : Result
        data object NotRegistered : Result
        /** The registry could not be asked or did not give a date (the reason is for the log/tests only). */
        data class Unavailable(val reason: String) : Result
    }

    private data class Cached(val result: Result, val until: Instant)

    private val cache = object : LinkedHashMap<String, Cached>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Cached>) = size > CACHE_SIZE
    }
    private val inFlight = Semaphore(4)

    /** [domain] is the registrable domain in ASCII (punycode), e.g. "pea.co.th" or "xn--...". */
    fun lookup(domain: String): Result {
        val d = domain.lowercase().trimEnd('.')
        val now = clock()
        synchronized(cache) { cache[d]?.takeIf { it.until.isAfter(now) }?.let { return it.result } }
        val result = fetch(d)
        // Which TLD and why, never the domain: a registry that limits us shows up here. Not retried at
        // once: .th refused 37 lookups in a row after a burst of ours, and asking again only extends that.
        if (result is Result.Unavailable && result.reason != "no_rdap_server") println("check-api: rdap .${d.substringAfterLast('.')} ${result.reason}")
        val ttl = when (result) {
            is Result.Registered -> REGISTERED_TTL
            is Result.Unavailable -> FAILURE_TTL
            Result.NotRegistered -> SUCCESS_TTL
        }
        synchronized(cache) { cache[d] = Cached(result, now.plus(ttl)) }
        return result
    }

    private fun fetch(d: String): Result {
        val tld = d.substringAfterLast('.')
        val base = servers[tld] ?: return Result.Unavailable("no_rdap_server")
        if (!inFlight.tryAcquire(2, TimeUnit.SECONDS)) return Result.Unavailable("busy")
        try {
            val (status, body) = runCatching { get(URI.create(base.trimEnd('/') + "/domain/" + d)) }
                .getOrElse { return Result.Unavailable("error_${it.javaClass.simpleName}") }
            return when (status) {
                200 -> registration(body)?.let { Result.Registered(it) } ?: Result.Unavailable("no_date")
                404 -> Result.NotRegistered
                else -> Result.Unavailable("http_$status")
            }
        } finally {
            inFlight.release()
        }
    }

    /** Refreshes the bootstrap from IANA; keeps the current one if that fails. */
    fun refreshBootstrap() {
        runCatching {
            val (status, body) = get(URI.create(BOOTSTRAP_URL))
            if (status == 200) parseBootstrap(body).takeIf { it.size > 100 }?.let { servers = it }
        }
    }

    companion object {
        const val BOOTSTRAP_URL = "https://data.iana.org/rdap/dns.json"
        private const val CACHE_SIZE = 5000
        /** A registration date does not change; asking less often keeps clear of the registries' limits. */
        private val REGISTERED_TTL: Duration = Duration.ofDays(7)
        private val SUCCESS_TTL: Duration = Duration.ofHours(24)
        private val FAILURE_TTL: Duration = Duration.ofMinutes(10)
        private val json = Json { ignoreUnknownKeys = true }

        fun bundledBootstrap(): String =
            DomainAge::class.java.getResourceAsStream("/rdap-dns.json")!!.bufferedReader(Charsets.UTF_8).readText()

        /** IANA format: {"services": [[["com","net"], ["https://.../"]], ...]}; the first https URL is used. */
        fun parseBootstrap(text: String): Map<String, String> {
            val out = HashMap<String, String>()
            for (svc in json.parseToJsonElement(text).jsonObject["services"]!!.jsonArray) {
                val pair = svc.jsonArray
                val url = pair[1].jsonArray.map { it.jsonPrimitive.content }.firstOrNull { it.startsWith("https://") } ?: continue
                pair[0].jsonArray.forEach { out[it.jsonPrimitive.content.lowercase()] = url }
            }
            return out
        }

        /** The "registration" event of an RDAP domain answer. */
        fun registration(body: String): Instant? = runCatching {
            (json.parseToJsonElement(body) as JsonObject)["events"]?.jsonArray
                ?.map { it.jsonObject }
                ?.firstOrNull { it["eventAction"]?.jsonPrimitive?.content == "registration" }
                ?.get("eventDate")?.jsonPrimitive?.content
                ?.let { runCatching { Instant.parse(it) }.getOrElse { _ -> java.time.OffsetDateTime.parse(it).toInstant() } }
        }.getOrNull()

        private val client: HttpClient = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
            .connectTimeout(Duration.ofSeconds(4)).followRedirects(HttpClient.Redirect.NORMAL).build()

        fun httpGet(uri: URI): Pair<Int, String> {
            val req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                .header("Accept", "application/rdap+json, application/json")
                .header("User-Agent", "OnTumMai-check-api/1 (domain age lookup)").GET().build()
            val res = client.send(req, HttpResponse.BodyHandlers.ofInputStream())
            val body = res.body().use { it.readNBytes(1_000_000) }.decodeToString()
            return res.statusCode() to body
        }
    }
}

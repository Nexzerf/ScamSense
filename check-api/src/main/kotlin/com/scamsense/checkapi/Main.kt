package com.scamsense.checkapi

import com.scamsense.core.ai.MessageModel
import com.scamsense.core.ai.OnnxMessageModel
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.PhoneAnalyzer
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.ScamAnalyzer
import com.scamsense.core.engine.TextNormalizer
import com.scamsense.core.engine.UrlAnalyzer
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * Message, link and phone checker for the website. Privacy: what is checked stays in memory and is
 * never written to disk or to the log; nothing about a request is kept except a per-IP counter for
 * rate limiting. Links are never opened.
 *
 * POST /check          {"text": "..."}                    the original endpoint (one box, type detected), unchanged
 * POST /check/message  {"text": "..."}                    a message; each link in it also checked as in /check/url
 * POST /check/url      {"url": "...", "inspect": false}   one link: structure, threat lists (see URL-CHECK.md)
 * POST /check/phone    {"text": "..."}                    a phone number
 * POST /check/auto     {"text": "..."}                    one box: a lone link, a lone number, or a message whose
 *                                                          links and numbers are each checked too (the website uses this)
 * GET  /health         {"ok": true, "model": "ready" | "missing", "feeds": ...}
 */

private val env = System.getenv()
private val PORT = env["PORT"]?.toIntOrNull() ?: 7860
private val MODEL_DIR = File(env["MODEL_DIR"] ?: "/app/model")
private val FEED_DIR = env["FEED_DIR"]?.takeIf { it.isNotBlank() }?.let(::File)
/** Free abuse.ch Auth-Key: when set, the URLhaus list is downloaded every hour (FeedFetcher). Never logged. */
private val URLHAUS_AUTH_KEY = env["URLHAUS_AUTH_KEY"]?.trim()?.takeIf { it.isNotEmpty() }
private val ALLOWED_ORIGINS = (env["ALLOWED_ORIGINS"] ?: "https://ontummai.pncs.space")
    .split(',').map { it.trim().trimEnd('/') }.filter { it.isNotEmpty() }.toSet()
private val RATE_PER_MINUTE = env["RATE_PER_MINUTE"]?.toIntOrNull() ?: 20

fun main() {
    val modelFile = File(MODEL_DIR, "model.int8.onnx")
    val vocabFile = File(MODEL_DIR, "vocab.tsv")
    // The model is optional: without it, links and numbers are checked as before and messages by
    // the rules alone, and every answer says the AI is missing.
    val model = if (modelFile.isFile && vocabFile.isFile) runCatching { OnnxMessageModel(modelFile, vocabFile, threads = 2) }
        .onFailure { println("check-api: model not loaded (${it.javaClass.simpleName})") }.getOrNull() else null
    // With a URLhaus key and no FEED_DIR, snapshots go to a temporary folder: Render's free tier has
    // no lasting disk, so the list is downloaded again after each restart.
    val feedDir = FEED_DIR ?: URLHAUS_AUTH_KEY?.let { File(System.getProperty("java.io.tmpdir"), "ontummai-feeds") }
    val feeds = FeedStore(feedDir).also { it.reload() }
    val feedTasks = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "feeds").apply { isDaemon = true } }
    // Picks up a new snapshot an operator (or a scheduled job) put in FEED_DIR, without a restart.
    feedTasks.scheduleWithFixedDelay({ runCatching { feeds.reload() } }, 10, 10, TimeUnit.MINUTES)
    URLHAUS_AUTH_KEY?.let { key ->
        val fetcher = FeedFetcher(feeds, key)
        feedTasks.scheduleWithFixedDelay({ runCatching { fetcher.fetchUrlhaus() } }, 5, FeedFetcher.INTERVAL.toSeconds(), TimeUnit.SECONDS)
    }
    // Domain age from the registries' RDAP services (only the domain name is sent). DOMAIN_AGE=off turns it off.
    val domainAge = if (env["DOMAIN_AGE"]?.trim()?.lowercase() == "off") null else DomainAge()
    domainAge?.let { d -> feedTasks.scheduleWithFixedDelay({ d.refreshBootstrap() }, 1, 24 * 60, TimeUnit.MINUTES) }
    // Cloudflare URL Scanner: only when both are set (free account: every scan is public, see UrlScanner).
    val scanner = env["CF_ACCOUNT_ID"]?.trim()?.takeIf { it.isNotEmpty() }?.let { acc ->
        env["CF_URLSCAN_TOKEN"]?.trim()?.takeIf { it.isNotEmpty() }?.let { tok -> UrlScanner(acc, tok, domainAge = domainAge) }
    }
    // Known short links are followed to their destination (only the short-link service is asked). SHORTLINKS=off turns it off.
    val shortLinks = if (env["SHORTLINKS"]?.trim()?.lowercase() == "off") null else ShortLinks()
    // Google Safe Browsing (hash prefixes only): when SAFE_BROWSING_KEY is set.
    val safeBrowsing = env["SAFE_BROWSING_KEY"]?.trim()?.takeIf { it.isNotEmpty() }?.let { SafeBrowsing(it) }
    val api = CheckApi(model, feeds, RateLimiter(RATE_PER_MINUTE), domainAge, scanner, shortLinks, safeBrowsing)

    val server = HttpServer.create(InetSocketAddress(PORT), 64)
    server.executor = Executors.newFixedThreadPool(8)
    server.createContext("/") { ex ->
        runCatching {
            cors(ex)
            val body = if (ex.requestMethod == "POST") ex.requestBody.readNBytes(CheckApi.MAX_BODY_BYTES + 1) else ByteArray(0)
            val r = api.handle(ex.requestMethod, ex.requestURI.path, body, clientIp(ex))
            when {
                r.status == 204 -> ex.sendResponseHeaders(204, -1)
                r.bytes != null -> {
                    ex.responseHeaders.add("Content-Type", r.contentType ?: "application/octet-stream")
                    ex.sendResponseHeaders(r.status, r.bytes.size.toLong())
                    ex.responseBody.use { it.write(r.bytes) }
                }
                else -> send(ex, r.status, r.body!!)
            }
        }.onFailure { runCatching { send(ex, 500, buildJsonObject { put("error", "server") }) } }
        ex.close()
    }
    server.start()
    println("check-api: listening on :$PORT, origins=$ALLOWED_ORIGINS, model=${if (model != null) modelFile.length().toString() + " bytes" else "missing"}, feeds=${feeds.coverage()}, scan=${if (scanner != null) "ready" else "off"}, safeBrowsing=${if (safeBrowsing != null) "ready" else "off"}")
}

/** Everything but the socket: routes, limits and answers, so it can be tested without a server. */
class CheckApi(
    model: MessageModel?,
    private val feeds: FeedStore,
    private val limiter: RateLimiter,
    domainAge: DomainAge? = null,
    private val scanner: UrlScanner? = null,
    shortLinks: ShortLinks? = null,
    private val safeBrowsing: SafeBrowsing? = null,
) {

    /** A JSON answer, or [bytes] of [contentType] (the scan screenshot). */
    data class Response(val status: Int, val body: JsonElement?, val bytes: ByteArray? = null, val contentType: String? = null)

    private val recording = model?.let(::RecordingModel)
    private val analyzer = ScamAnalyzer(messageModel = { recording })
    private val urls = UrlRiskService(feeds, domainAge = domainAge, scanAvailable = scanner != null, shortLinks = shortLinks, safeBrowsing = safeBrowsing)
    /** Polling a scan's result: a few requests a minute per visitor, kept apart from the check limit. */
    private val pollLimiter = RateLimiter(40)
    /** Two inferences at a time: the free host has 2 vCPUs. Links and numbers do not wait for it. */
    private val inference = Semaphore(2, true)
    val modelReady: Boolean get() = recording != null

    init {
        analyzer.warmUp()
        if (recording != null) analyzer.analyze(CheckType.MESSAGE, "ทดสอบระบบ บัญชีของคุณถูกระงับ กรุณายืนยันตัวตน")
    }

    fun handle(method: String, rawPath: String, body: ByteArray, ip: String): Response {
        val path = rawPath.trimEnd('/').ifEmpty { "/" }
        if (method == "OPTIONS") return Response(204, null)
        if (path == "/health" || path == "/") return Response(200, buildJsonObject {
            put("ok", true); put("engine", ENGINE)
            put("model", if (modelReady) "ready" else "missing")
            put("feeds", feeds.coverage())
            put("scan", if (scanner != null) "ready" else "off")
            put("safeBrowsing", if (safeBrowsing != null) "ready" else "off")
            put("about", "Checker for https://ontummai.pncs.space/check/. POST /check/message, /check/url, /check/phone (and /check)")
        })
        if (path.startsWith("/check/url/scan")) return scan(method, path, body, ip)
        val route = when (path) { "/check", "/check/message", "/check/url", "/check/phone", "/check/auto" -> path; else -> return Response(404, error("not_found")) }
        if (method != "POST") return Response(405, error("method"))
        if (!limiter.allowed(ip)) return Response(429, error("rate_limited"))
        if (body.size > MAX_BODY_BYTES) return Response(413, error("too_long"))
        val obj = runCatching { Json.parseToJsonElement(body.decodeToString()).jsonObject }.getOrNull() ?: return Response(400, error("bad_request"))
        return when (route) {
            "/check/url" -> checkUrl(obj)
            "/check/phone" -> text(obj)?.let { analyze(CheckType.PHONE, it, links = false) } ?: Response(400, error("bad_request"))
            "/check/message" -> text(obj)?.let { analyze(CheckType.MESSAGE, it, links = true) } ?: Response(400, error("bad_request"))
            "/check/auto" -> text(obj)?.let(::auto) ?: Response(400, error("bad_request"))
            else -> text(obj)?.let { analyze(detectType(it), it, links = false) } ?: Response(400, error("bad_request"))
        }
    }

    /**
     * POST /check/url/scan {"url"}: open the page in Cloudflare's URL Scanner (public scan, query string cut).
     * GET /check/url/scan/{id}: the result ("pending" while it runs). GET /check/url/scan/{id}/screenshot.png.
     */
    private fun scan(method: String, path: String, body: ByteArray, ip: String): Response {
        val s = scanner ?: return Response(503, error("scan_off"))
        val parts = path.removePrefix("/check/url/scan").trim('/').split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty()) {
            if (method != "POST") return Response(405, error("method"))
            if (!limiter.allowed(ip)) return Response(429, error("rate_limited"))
            if (body.size > MAX_BODY_BYTES) return Response(413, error("too_long"))
            val obj = runCatching { Json.parseToJsonElement(body.decodeToString()).jsonObject }.getOrNull()
            val url = obj?.get("url")?.jsonPrimitive?.content ?: return Response(400, error("bad_request"))
            val link = (UrlInput.parse(url) as? LinkInput.Ok)?.link ?: return Response(422, error("invalid_url"))
            // Which chat app the link came from: the page is opened as that app's browser on an Android phone.
            val from = UrlScanner.OpenedFrom.of(runCatching { obj["from"]?.jsonPrimitive?.content }.getOrNull())
            return when (val r = s.submit(link, from)) {
                is UrlScanner.Submit.Ok -> Response(200, buildJsonObject {
                    put("scan", r.scanId); put("sentUrl", r.sentUrl); put("visibility", "public"); put("openedAs", from.id)
                })
                is UrlScanner.Submit.Refused -> Response(if (r.code == "failed") 502 else 429, buildJsonObject {
                    put("error", "scan_${r.code}"); if (r.retryAfterSeconds > 0) put("retryAfter", r.retryAfterSeconds)
                })
            }
        }
        if (method != "GET") return Response(405, error("method"))
        if (!pollLimiter.allowed(ip)) return Response(429, error("rate_limited"))
        val id = parts[0]
        if (!UrlScanner.validId(id)) return Response(404, error("not_found"))
        return when {
            parts.size == 1 -> s.result(id)?.let { Response(200, it) } ?: Response(502, error("scan_unavailable"))
            parts.size == 2 && parts[1] == "screenshot.png" ->
                s.screenshot(id)?.let { Response(200, null, it, "image/png") } ?: Response(404, error("not_found"))
            else -> Response(404, error("not_found"))
        }
    }

    private fun text(o: JsonObject): String? = runCatching { o["text"]?.jsonPrimitive?.content }.getOrNull()?.take(MAX_TEXT_CHARS)

    private fun checkUrl(o: JsonObject): Response {
        val url = runCatching { o["url"]?.jsonPrimitive?.content }.getOrNull() ?: return Response(400, error("bad_request"))
        val inspect = runCatching { o["inspect"]?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: false
        return when (val p = UrlInput.parse(url)) {
            is LinkInput.Refused -> Response(422, buildJsonObject { put("error", "invalid_url"); put("reason", p.code) })
            is LinkInput.Ok -> Response(200, urls.check(p.link, inspect).toJson(URL_ENGINE))
        }
    }

    /**
     * One box, sorted out here: a lone link gets the link check, a lone number the number check,
     * anything else the message check, which also checks every link and every number inside it on
     * its own. Answer: {"kind": "link" | "phone" | "message", and "link" or "result"}.
     */
    private fun auto(input: String): Response {
        val t = input.trim()
        if (t.isNotEmpty() && t.none { it.isWhitespace() } && UrlAnalyzer.extract(t).size == 1) {
            (UrlInput.parse(t) as? LinkInput.Ok)?.let { ok ->
                return Response(200, buildJsonObject { put("kind", "link"); put("link", urls.check(ok.link).toJson(URL_ENGINE)) })
            }
        }
        val type = if (detectType(t) == CheckType.PHONE) CheckType.PHONE else CheckType.MESSAGE
        val r = analyze(type, input, links = type == CheckType.MESSAGE)
        if (r.status != 200) return r
        var result = r.body!!.jsonObject
        if (type == CheckType.MESSAGE) {
            // Each number in the message on its own (rules only, no model): known scam lists, foreign
            // or premium numbers. The message verdict above already counts them once.
            val phones = PhoneAnalyzer.extract(input).take(10).mapNotNull { p ->
                (analyzer.analyze(CheckType.PHONE, p.display) as? AnalysisOutcome.Success)?.result?.let { pr ->
                    buildJsonObject {
                        put("number", p.display)
                        put("level", pr.level.name.lowercase())
                        put("summary", pr.summary)
                        putJsonArray("reasons") { pr.signals.filter { it.weight != 0 }.sortedByDescending { it.weight }.take(3).forEach { add(JsonPrimitive(it.title)) } }
                    }
                }
            }
            result = JsonObject(result + ("phoneChecks" to buildJsonArray { phones.forEach { add(it) } }))
        }
        return Response(200, buildJsonObject { put("kind", if (type == CheckType.PHONE) "phone" else "message"); put("result", result) })
    }

    private fun analyze(type: CheckType, input: String, links: Boolean): Response {
        val needsModel = type == CheckType.MESSAGE && recording != null
        if (needsModel && !inference.tryAcquire(20, TimeUnit.SECONDS)) return Response(503, error("busy"))
        val (outcome, probability) = try {
            recording?.last?.remove()
            analyzer.analyze(type, input) to recording?.last?.get()
        } finally {
            if (needsModel) inference.release()
        }
        return when (outcome) {
            is AnalysisOutcome.Invalid -> Response(422, buildJsonObject { put("error", "invalid"); put("message", outcome.message) })
            is AnalysisOutcome.Success -> {
                val base = toJson(outcome.result, probability, modelReady)
                if (!links) return Response(200, base)
                // Each link in the message, checked as a link (never opened). A list match keeps its
                // warning even when the words of the message look ordinary; the message score itself
                // is not changed, so no evidence is counted twice.
                val reports = UrlAnalyzer.extract(input).mapNotNull { u ->
                    (UrlInput.parse(u.raw) as? LinkInput.Ok)?.let { urls.check(it.link) }
                }
                val listed = reports.any { r -> r.evidence.any { it.source == "feed" } }
                Response(200, JsonObject(base.jsonObject + mapOf(
                    "level" to JsonPrimitive(if (listed) "dangerous" else base.jsonObject["level"]!!.jsonPrimitive.content),
                    "listedLink" to JsonPrimitive(listed),
                    "links" to buildJsonArray { reports.forEach { add(it.toJson(URL_ENGINE)) } },
                )))
            }
        }
    }

    companion object {
        const val MAX_BODY_BYTES = 32 * 1024
        /** The app's own input cap; longer text is cut the same way the app cuts it. */
        const val MAX_TEXT_CHARS = TextNormalizer.MAX_INPUT_CHARS
        const val ENGINE = "OnTumMai v1.47.0 (rules + message-ai-v7)"
        /** Version of the link checker (/check/url and the links of /check/message). */
        const val URL_ENGINE = "url-check 1 (app v1.47.0 link rules + Public Suffix List + threat lists)"
    }
}

/** Remembers the model's probability for the request being handled, to show it next to the verdict. */
private class RecordingModel(private val inner: MessageModel) : MessageModel {
    val last = ThreadLocal<Float?>()
    override fun scamProbability(text: String): Float? = inner.scamProbability(text).also { last.set(it) }
    override fun callScamProbability(window: String): Float? = inner.callScamProbability(window)
}

/**
 * The app asks the user what they are checking; the website's original box is one box. A box that
 * holds only a link is checked as a link, only a phone number as a number, anything else as a
 * message (which still checks the links and numbers inside it).
 */
fun detectType(input: String): CheckType {
    val t = input.trim()
    if (t.isEmpty()) return CheckType.MESSAGE
    val urls = UrlAnalyzer.extract(t)
    if (urls.isNotEmpty() && !t.contains(Regex("\\s")) ) return CheckType.LINK
    val phoneOnly = t.all { it.isDigit() || it in " -+().#" } && t.count { it.isDigit() } >= 3
    if (phoneOnly && PhoneAnalyzer.extract(t, minDigits = 3).isNotEmpty()) return CheckType.PHONE
    return CheckType.MESSAGE
}

/** The original answer of POST /check (kept field for field; new fields are only added). */
fun toJson(r: RiskResult, probability: Float?, modelReady: Boolean = true): JsonElement = buildJsonObject {
    put("type", r.type.name.lowercase())
    put("level", r.level.name.lowercase())
    put("score", r.score)
    put("block", r.shouldBlock)
    put("summary", r.summary)
    putJsonArray("signals") {
        for (s in r.signals) add(buildJsonObject {
            put("category", s.category.name.lowercase())
            put("title", s.title)
            put("detail", s.detail)
            put("evidence", s.evidence?.let(::JsonPrimitive) ?: JsonNull)
            put("weight", s.weight)
        })
    }
    putJsonArray("advice") { r.advice.forEach { add(JsonPrimitive(it)) } }
    put("scamType", r.matchedScamType?.let(::JsonPrimitive) ?: JsonNull)
    putJsonArray("urls") { r.extractedUrls.forEach { add(JsonPrimitive(it)) } }
    putJsonArray("phones") { r.extractedPhones.forEach { add(JsonPrimitive(it)) } }
    putJsonObject("ai") {
        put("used", probability != null)
        put("probability", probability?.let { JsonPrimitive(Math.round(it * 1000) / 1000.0) } ?: JsonNull)
        put("threshold", ScamAnalyzer.AI_THRESHOLD.toDouble())
        // New: says plainly when the server has no model (rules only).
        if (!modelReady) put("state", "missing")
    }
    put("elapsedMs", r.elapsedMs)
    put("engine", CheckApi.ENGINE)
}

// ------------------------------------------------------------------ HTTP plumbing

private fun error(code: String) = buildJsonObject { put("error", code) }

private fun cors(ex: HttpExchange) {
    val h = ex.responseHeaders
    val origin = ex.requestHeaders.getFirst("Origin")?.trimEnd('/')
    if (origin != null && (origin in ALLOWED_ORIGINS || "*" in ALLOWED_ORIGINS)) {
        h.add("Access-Control-Allow-Origin", origin)
        h.add("Vary", "Origin")
        h.add("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        h.add("Access-Control-Allow-Headers", "Content-Type")
        h.add("Access-Control-Max-Age", "86400")
    }
    h.add("X-Content-Type-Options", "nosniff")
    h.add("Cache-Control", "no-store")
    h.add("Referrer-Policy", "no-referrer")
}

private fun send(ex: HttpExchange, status: Int, body: JsonElement) {
    val bytes = body.toString().toByteArray(Charsets.UTF_8)
    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
    ex.sendResponseHeaders(status, bytes.size.toLong())
    ex.responseBody.use { it.write(bytes) }
}

/**
 * The host's proxy is in front: Render's goes through Cloudflare, which sets CF-Connecting-IP itself
 * (a visitor can't fake it); otherwise the visitor is the first X-Forwarded-For entry.
 */
private fun clientIp(ex: HttpExchange): String =
    ex.requestHeaders.getFirst("CF-Connecting-IP")?.trim()?.takeIf { it.isNotEmpty() }
        ?: ex.requestHeaders.getFirst("X-Forwarded-For")?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }
        ?: ex.remoteAddress.address.hostAddress

/** At most [perMinute] checks per visitor per minute (fixed window, in memory only), for all endpoints together. */
class RateLimiter(private val perMinute: Int, private val now: () -> Long = System::currentTimeMillis) {
    private class Window(var start: Long, var count: Int)
    private val windows = ConcurrentHashMap<String, Window>()

    fun allowed(ip: String): Boolean {
        val t = now()
        if (windows.size > 50_000) windows.entries.removeIf { t - it.value.start > 60_000 }
        val w = windows.computeIfAbsent(ip) { Window(t, 0) }
        synchronized(w) {
            if (t - w.start > 60_000) { w.start = t; w.count = 0 }
            w.count++
            return w.count <= perMinute
        }
    }
}

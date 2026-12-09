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
import kotlinx.serialization.json.JsonPrimitive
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
 * Message checker for the website. Privacy: the text is checked in memory and never written to
 * disk or to the log; nothing about a request is kept except a per-IP counter for rate limiting.
 *
 * POST /check   body {"text": "..."}  ->  the app's verdict (see [toJson])
 * GET  /health  ->  {"ok": true, ...}
 */

private val env = System.getenv()
private val PORT = env["PORT"]?.toIntOrNull() ?: 7860
private val MODEL_DIR = File(env["MODEL_DIR"] ?: "/app/model")
private val ALLOWED_ORIGINS = (env["ALLOWED_ORIGINS"] ?: "https://ontummai.pncs.space")
    .split(',').map { it.trim().trimEnd('/') }.filter { it.isNotEmpty() }.toSet()
private val RATE_PER_MINUTE = env["RATE_PER_MINUTE"]?.toIntOrNull() ?: 20
private const val MAX_BODY_BYTES = 32 * 1024
/** The app's own input cap; longer text is cut the same way the app cuts it. */
private const val MAX_TEXT_CHARS = TextNormalizer.MAX_INPUT_CHARS
private const val ENGINE = "OnTumMai v1.40.0 (rules + message-ai-v3-mix)"

private val json = Json { ignoreUnknownKeys = true }

/** Remembers the model's probability for the request being handled, to show it next to the verdict. */
private class RecordingModel(private val inner: MessageModel) : MessageModel {
    val last = ThreadLocal<Float?>()
    override fun scamProbability(text: String): Float? = inner.scamProbability(text).also { last.set(it) }
    override fun callScamProbability(window: String): Float? = inner.callScamProbability(window)
}

private lateinit var model: RecordingModel
private lateinit var analyzer: ScamAnalyzer

/** Two inferences at a time: the free Space has 2 vCPUs; more would only queue inside ONNX Runtime. */
private val inference = Semaphore(2, true)

fun main() {
    val modelFile = File(MODEL_DIR, "model.int8.onnx")
    val vocabFile = File(MODEL_DIR, "vocab.tsv")
    require(modelFile.isFile && vocabFile.isFile) { "model.int8.onnx and vocab.tsv are needed in $MODEL_DIR" }
    model = RecordingModel(OnnxMessageModel(modelFile, vocabFile, threads = 2))
    analyzer = ScamAnalyzer(messageModel = { model })
    analyzer.warmUp()
    analyzer.analyze(CheckType.MESSAGE, "ทดสอบระบบ บัญชีของคุณถูกระงับ กรุณายืนยันตัวตน") // loads the model now, not on the first visitor

    val server = HttpServer.create(InetSocketAddress(PORT), 64)
    server.executor = Executors.newFixedThreadPool(8)
    server.createContext("/") { ex -> runCatching { route(ex) }.onFailure { runCatching { send(ex, 500, error("server")) } }; ex.close() }
    server.start()
    println("check-api: listening on :$PORT, origins=$ALLOWED_ORIGINS, model=${modelFile.length()} bytes")
}

private fun route(ex: HttpExchange) {
    val path = ex.requestURI.path.trimEnd('/').ifEmpty { "/" }
    cors(ex)
    when {
        ex.requestMethod == "OPTIONS" -> { ex.sendResponseHeaders(204, -1) }
        path == "/health" || path == "/" -> send(ex, 200, buildJsonObject {
            put("ok", true); put("engine", ENGINE)
            put("about", "Message checker for https://ontummai.pncs.space/check/. POST /check {\"text\": \"...\"}")
        })
        path == "/check" && ex.requestMethod == "POST" -> check(ex)
        path == "/check" -> send(ex, 405, error("method"))
        else -> send(ex, 404, error("not_found"))
    }
}

private fun check(ex: HttpExchange) {
    if (!allowed(clientIp(ex))) return send(ex, 429, error("rate_limited"))
    val bytes = ex.requestBody.readNBytes(MAX_BODY_BYTES + 1)
    if (bytes.size > MAX_BODY_BYTES) return send(ex, 413, error("too_long"))
    val text = runCatching { json.parseToJsonElement(bytes.decodeToString()).jsonObject["text"]?.jsonPrimitive?.content }
        .getOrNull() ?: return send(ex, 400, error("bad_request"))
    val input = text.take(MAX_TEXT_CHARS)
    val type = detectType(input)

    if (!inference.tryAcquire(20, TimeUnit.SECONDS)) return send(ex, 503, error("busy"))
    val (outcome, probability) = try {
        model.last.remove()
        analyzer.analyze(type, input) to model.last.get()
    } finally {
        inference.release()
    }
    when (outcome) {
        is AnalysisOutcome.Invalid -> send(ex, 422, buildJsonObject { put("error", "invalid"); put("message", outcome.message) })
        is AnalysisOutcome.Success -> send(ex, 200, toJson(outcome.result, probability))
    }
}

/**
 * The app asks the user what they are checking; the website has one box. A box that holds only
 * a link is checked as a link, only a phone number as a number, anything else as a message
 * (which still checks the links and numbers inside it).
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

private fun toJson(r: RiskResult, probability: Float?): JsonElement = buildJsonObject {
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
    }
    put("elapsedMs", r.elapsedMs)
    put("engine", ENGINE)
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

private class Window(var start: Long, var count: Int)
private val windows = ConcurrentHashMap<String, Window>()

/** At most [RATE_PER_MINUTE] checks per visitor per minute (fixed window, in memory only). */
private fun allowed(ip: String): Boolean {
    val now = System.currentTimeMillis()
    if (windows.size > 50_000) windows.entries.removeIf { now - it.value.start > 60_000 }
    val w = windows.computeIfAbsent(ip) { Window(now, 0) }
    synchronized(w) {
        if (now - w.start > 60_000) { w.start = now; w.count = 0 }
        w.count++
        return w.count <= RATE_PER_MINUTE
    }
}

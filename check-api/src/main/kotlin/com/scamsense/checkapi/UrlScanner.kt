package com.scamsense.checkapi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.ProxySelector
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Opens a link in Cloudflare's URL Scanner (a browser on Cloudflare's machines, not on this server) and
 * returns what it saw: a phone-sized screenshot, where the link really ended up, and Cloudflare's own
 * malicious/phishing verdict at the time of the scan.
 *
 * Only on the visitor's explicit request (a button that says so). The free plan allows Public scans
 * only (checked 2026-12-18, https://developers.cloudflare.com/security-center/investigate/scan-limits/):
 * every scan is listed on Cloudflare Radar and searchable. So the query string and fragment, where
 * personal tokens usually are, are cut before the link is sent. Limits of that plan: 5,000 public scans
 * a month and one every 10 seconds; this keeps to [MIN_GAP] and [DAILY_CAP].
 *
 * Needs env CF_ACCOUNT_ID and CF_URLSCAN_TOKEN (Custom Token, Account > URL Scanner > Edit). The token is
 * never sent to the browser or logged: screenshots go through this server.
 */
class UrlScanner(
    private val accountId: String,
    private val token: String,
    private val http: Http = Http.Real,
    /** Asked for a page's domain only when its title names a brand ([PageClaims]). */
    private val domainAge: DomainAge? = null,
    private val clock: () -> Instant = Instant::now,
) {
    interface Http {
        fun send(method: String, uri: URI, token: String, json: String?): Pair<Int, ByteArray>

        object Real : Http {
            private val client = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
                .connectTimeout(Duration.ofSeconds(6)).build()

            override fun send(method: String, uri: URI, token: String, json: String?): Pair<Int, ByteArray> {
                val b = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", "OnTumMai-check-api/1")
                val req = if (json != null) b.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json)).build() else b.GET().build()
                val res = client.send(req, HttpResponse.BodyHandlers.ofInputStream())
                return res.statusCode() to res.body().use { it.readNBytes(MAX_BYTES + 1) }
            }
        }
    }

    sealed interface Submit {
        data class Ok(val scanId: String, val sentUrl: String) : Submit
        /** busy (wait [retryAfterSeconds]), quota (today's share used), failed (Cloudflare refused or unreachable). */
        data class Refused(val code: String, val retryAfterSeconds: Long = 0) : Submit
    }

    private val base = "https://api.cloudflare.com/client/v4/accounts/${URLEncoder.encode(accountId, Charsets.UTF_8)}/urlscanner/v2"
    private var lastSubmit: Instant = Instant.EPOCH
    private var day: LocalDate = LocalDate.MIN
    private var usedToday = 0

    /**
     * How the page is opened: as a Thai visitor's Android phone that tapped the link in a chat app's
     * built-in browser. Scam and gambling sites often show their real page only to such visitors and a
     * harmless one to desktop browsers and scanners.
     */
    enum class OpenedFrom(val id: String, val userAgent: String, val referer: String?) {
        LINE("line", "$ANDROID_WV Line/14.21.1/IAB", null),
        TELEGRAM("telegram", "$ANDROID_WV Telegram-Android/11.5.3 (Samsung SM-A546E; Android 14; SDK 34; AVERAGE)", null),
        MESSENGER("messenger", "$ANDROID_WV [FB_IAB/Orca-Android;FBAV/489.0.0.53.109;]", "https://l.facebook.com/"),
        ANDROID("android", ANDROID_CHROME, null);

        companion object {
            fun of(id: String?): OpenedFrom = entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: LINE
        }
    }

    fun submit(link: ParsedLink, from: OpenedFrom = OpenedFrom.LINE): Submit {
        val sent = shareableUrl(link)
        synchronized(this) {
            val now = clock()
            val today = LocalDate.ofInstant(now, ZoneOffset.UTC)
            if (today != day) { day = today; usedToday = 0 }
            if (usedToday >= DAILY_CAP) return Submit.Refused("quota")
            val wait = Duration.between(now, lastSubmit.plus(MIN_GAP))
            if (!wait.isNegative && !wait.isZero) return Submit.Refused("busy", (wait.toMillis() + 999) / 1000)
            lastSubmit = now; usedToday++
        }
        val body = buildJsonObject {
            put("url", sent)
            put("visibility", "Public")
            putJsonArray("screenshotsResolutions") { add(JsonPrimitive("mobile")) }
            put("customagent", from.userAgent)
            from.referer?.let { put("referer", it) }
            putJsonObject("customHeaders") { put("Accept-Language", "th-TH,th;q=0.9,en;q=0.5") }
        }.toString()
        val (status, bytes) = runCatching { http.send("POST", URI.create("$base/scan"), token, body) }
            .getOrElse { return Submit.Refused("failed") }
        val obj = parse(bytes)
        if (status in 200..299) obj?.str("uuid")?.takeIf(::validId)?.let { return Submit.Ok(it, sent) }
        // "hostname was recently scanned": reuse the newest scan of the same address, if there is one.
        if (status == 409 || status == 429) recent(sent)?.let { return Submit.Ok(it, sent) }
        return Submit.Refused(if (status == 429) "busy" else "failed", if (status == 429) MIN_GAP.toSeconds() else 0)
    }

    private fun recent(sent: String): String? = search("task.url:\"${sent.replace("\"", "")}\"", 1).firstOrNull()

    /** Scan ids matching a URL Scanner search (public scans and this account's), newest first as Cloudflare lists them. */
    private fun search(query: String, size: Int): List<String> {
        val q = URLEncoder.encode(query, Charsets.UTF_8)
        val (status, bytes) = runCatching { http.send("GET", URI.create("$base/search?q=$q&size=$size"), token, null) }.getOrNull() ?: return emptyList()
        if (status != 200) return emptyList()
        val results = parse(bytes)?.get("results") as? JsonArray ?: return emptyList()
        return results.mapNotNull { (it as? JsonObject)?.obj("task")?.str("uuid")?.takeIf(::validId) }
    }

    /**
     * null = unknown scan id or Cloudflare unreachable; "pending" while it runs.
     * When Cloudflare refused to scan because the site was scanned recently (it does not rescan a busy
     * hostname), the newest earlier successful scan of the same address, else of the same hostname, is
     * returned instead, marked "reused" with what it was a scan of and when.
     */
    fun result(scanId: String): JsonObject? {
        val r = report(scanId) ?: return null
        if (r.str("status") != "failed") return r
        val errors = (r["errors"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.lowercase() }
        if (errors.none { "recently scanned" in it || "too many scans" in it }) return r
        val sent = r.str("submittedUrl") ?: return r
        val uri = runCatching { URI(sent) }.getOrNull()
        val host = uri?.host
        // Another scan of the same host stands in only for a site's front page: for any other path (a
        // short link, a page among many) it would be a different page.
        val frontPage = uri != null && (uri.path.isNullOrEmpty() || uri.path == "/")
        val candidates = (search("task.url:\"${sent.replace("\"", "")}\"", 5) +
            (if (frontPage && host != null) search("page.domain:\"${host.replace("\"", "")}\"", 5) else emptyList()))
            .distinct().filter { it != scanId }.take(MAX_REUSE_TRIES)
        for (c in candidates) {
            val old = report(c) ?: continue
            if (old.str("status") != "done") continue
            return JsonObject(old + mapOf(
                "reused" to JsonPrimitive(true),
                "refusedScan" to JsonPrimitive(scanId),
                "refusedReason" to (r["errors"] ?: JsonArray(emptyList())),
            ))
        }
        return r
    }

    private fun ageDays(registrable: String): Long? =
        (domainAge?.lookup(java.net.IDN.toASCII(registrable)) as? DomainAge.Result.Registered)
            ?.let { Duration.between(it.created, clock()).toDays().coerceAtLeast(0) }

    private fun report(scanId: String): JsonObject? {
        if (!validId(scanId)) return null
        val (status, bytes) = runCatching { http.send("GET", URI.create("$base/result/$scanId"), token, null) }.getOrNull() ?: return null
        if (status == 404) return buildJsonObject { put("status", "pending") }
        if (status != 200) return null
        val o = parse(bytes) ?: return null
        val task = o.obj("task"); val page = o.obj("page"); val overall = o.obj("verdicts")?.obj("overall")
        val success = task?.get("success")?.let { (it as? JsonPrimitive)?.booleanOrNull }
        val phishing = (o.obj("meta")?.obj("processors")?.obj("phishing")?.get("data") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
        val categories = (overall?.get("categories") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
        val processors = o.obj("meta")?.obj("processors")
        val siteCategories = categoryNames(processors)
        val title = page?.str("title")
        val done = success != false
        // The page as Chrome rendered it, once the scan is done: a loading screen or a blank page says
        // little in its title, but its text, meta tags and the links and hosts it loads still do.
        val dom = if (done) dom(scanId) else null
        val lists = o.obj("lists")
        val hosts = listOf("domains", "linkDomains").flatMap { k -> (lists?.get(k) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content } } +
            listOfNotNull(page?.str("domain"))
        val links = (o.obj("data")?.get("links") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val linkTexts = links.map { l -> "${l.str("href") ?: ""} ${l.str("text") ?: ""}" }
        // The free plan gives no DOM, so the words of the page's links stand in for its text.
        val wordsOfLinks = links.mapNotNull { it.str("text") }
        val g = gamblingSigns(title, dom, hosts, linkTexts, categories + siteCategories, finalHost = page?.str("domain"), linkWords = wordsOfLinks)
        val gambling = g.isNotEmpty()
        val visible = dom?.let(::visibleText)
        // Nothing to judge: no title and (almost) no text once rendered. Not "clean".
        // Without a DOM: no title and not one link with words on it.
        val empty = done && title.isNullOrBlank() && !gambling &&
            (if (dom != null) (visible?.length ?: 0) < MIN_TEXT else wordsOfLinks.none { it.isNotBlank() })
        // The page's own claim to be a bank, an agency or a brand it is not.
        val poses = if (done) PageClaims.impersonates(title, page?.str("url"), ::ageDays) else null
        val takenDown = PageClaims.isTakenDown(title)
        val botCheck = PageClaims.isBotCheck(title)
        if (success == false) {
            // Field names only (no link, no values): enough to see what Cloudflare sent for a failed scan.
            println("check-api: scan failed; keys=${o.keys.sorted()} task=${task?.keys?.sorted()} page=${page?.keys?.size ?: 0}")
        }
        return buildJsonObject {
            put("status", if (success == false) "failed" else "done")
            put("scanStatus", task?.str("status"))
            putJsonArray("errors") { errorTexts(task).forEach { add(JsonPrimitive(it)) } }
            put("submittedUrl", task?.str("url"))
            put("finalUrl", page?.str("url"))
            put("finalDomain", page?.str("domain"))
            put("title", page?.str("title")?.take(200))
            put("country", page?.str("country"))
            put("malicious", if (takenDown) true else overall?.get("malicious")?.let { (it as? JsonPrimitive)?.booleanOrNull })
            putJsonArray("categories") { categories.take(10).forEach { add(JsonPrimitive(it)) } }
            putJsonArray("siteCategories") { siteCategories.take(10).forEach { add(JsonPrimitive(it)) } }
            put("gambling", gambling)
            putJsonArray("gamblingSigns") { g.take(5).forEach { add(JsonPrimitive(it)) } }
            put("content", when { !done -> "unknown"; botCheck -> "blocked"; empty -> "empty"; dom == null && wordsOfLinks.isEmpty() && title.isNullOrBlank() -> "unknown"; else -> "ok" })
            // Brands the page poses as: the scanner's list, then our own reading of the title.
            putJsonArray("phishing") { (phishing + listOfNotNull(poses)).distinct().take(10).forEach { add(JsonPrimitive(it)) } }
            put("impersonates", poses)
            put("takenDown", takenDown)
            put("scannedAt", task?.str("time"))
            put("screenshot", if (success == false) null else "/check/url/scan/$scanId/screenshot.png")
            put("reportUrl", "https://radar.cloudflare.com/scan/$scanId")
        }
    }

    /**
     * The screenshot (PNG), or null: phone-sized first; a scan made by someone else (reused when Cloudflare
     * refused a rescan) may only have the desktop one, Cloudflare's default.
     */
    fun screenshot(scanId: String): ByteArray? {
        if (!validId(scanId)) return null
        for (size in listOf("mobile", "desktop")) {
            val (status, bytes) = runCatching {
                http.send("GET", URI.create("$base/screenshots/$scanId.png?resolution=$size"), token, null)
            }.getOrNull() ?: continue
            val png = bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()
            if (status == 200 && png && bytes.size <= MAX_BYTES) return bytes
        }
        return null
    }

    /** The rendered DOM (plain text from Cloudflare), at most [MAX_DOM] characters, or null. */
    /** The plan does not include page content ("DOM not available to account"): stop asking after the first refusal. */
    @Volatile private var domRefused = false

    private fun dom(scanId: String): String? {
        if (domRefused) return null
        val got = runCatching { http.send("GET", URI.create("$base/dom/$scanId"), token, null) }
        val (status, bytes) = got.getOrNull() ?: run {
            println("check-api: dom fetch error ${got.exceptionOrNull()?.javaClass?.simpleName}"); return null
        }
        // Status and size only (never the page): enough to see why a DOM was not read.
        if (status != 200) {
            // Cloudflare's own error title/detail (its words, no page content): why the DOM was refused.
            val why = parse(bytes)?.let { o -> (o["errors"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { e -> "${e.str("title")}: ${e.str("detail")}" } } }
            println("check-api: dom status=$status ${why?.joinToString("; ")?.take(300) ?: ""}")
            if (status == 400 && why.orEmpty().any { "not available to account" in it.lowercase() }) domRefused = true
        }
        return if (status == 200) bytes.decodeToString().take(MAX_DOM) else null
    }

    /** Cloudflare's own words for why a scan failed (task.errors: strings or objects with a message). */
    private fun errorTexts(task: JsonObject?): List<String> =
        (task?.get("errors") as? JsonArray).orEmpty().mapNotNull { e ->
            when (e) {
                is JsonPrimitive -> e.takeIf { it.isString }?.content
                is JsonObject -> listOf("message", "detail", "title", "error").firstNotNullOfOrNull { e.str(it) }
                else -> null
            }
        }.map { it.take(200) }.filter { it.isNotBlank() }.take(3)

    companion object {
        val MIN_GAP: Duration = Duration.ofSeconds(10)
        /** 5,000 a month on the free plan: about 160 a day, with a margin. */
        const val DAILY_CAP = 150
        const val MAX_BYTES = 5 * 1024 * 1024
        /** Earlier scans looked at when Cloudflare refuses to rescan a site. */
        const val MAX_REUSE_TRIES = 3
        const val MAX_DOM = 600_000
        private const val ANDROID_WV = "Mozilla/5.0 (Linux; Android 14; SM-A546E Build/UP1A.231005.007; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.135 Mobile Safari/537.36"
        private const val ANDROID_CHROME = "Mozilla/5.0 (Linux; Android 14; SM-A546E) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"
        /** Fewer visible characters than this, with no title: the page did not show anything to judge. */
        const val MIN_TEXT = 40

        /** Gambling words in a page's text (Thai and English); three different ones mark a gambling page. */
        private val GAMBLING_WORDS = Regex(
            "สล็อต|บาคาร่า|คาสิโน|แทงบอล|เว็บตรง|เครดิตฟรี|ฝากถอน|ฝาก-ถอน|หวยออนไลน์|แทงหวย|ยิงปลา|เดิมพัน|ค่ายเกม|สปินฟรี|" +
                "แตกง่าย|ไม่ผ่านเอเย่นต์|เว็บพนัน|รูเล็ต|ไฮโล|" +
                "(?i)\\b(casino|slots?|baccarat|sbobet|ufabet|pgslot|pg slot|betflik|jackpot|roulette|sportsbook|togel|jili|joker gaming)\\b"
        )
        /** Hosts a page loads or links to that belong to gambling games or brands. */
        private val GAMBLING_HOST = Regex(
            "(?<![a-z])(pgsoft|pg-soft|pgslot|jili|jiligames|joker\\d*|slotxo|pragmaticplay|spadegaming|askmebet|ambbet|sagaming|" +
                "sexybcrt|wmcasino|sbobet|ufabet|ufa\\d+|betflik|betflix|gclub|lsm99|casino|baccarat|slots?|lotto|huay)(?![a-z])"
        )
        private val TAGS = Regex("(?is)<script.*?</script>|<style.*?</style>|<[^>]+>")
        private val META_TEXT = Regex("(?i)<meta[^>]+(?:name|property)\\s*=\\s*[\"'](?:description|keywords|og:title|og:description)[\"'][^>]*content\\s*=\\s*[\"']([^\"']*)")

        fun visibleText(dom: String): String = TAGS.replace(dom, " ").replace(Regex("\\s+"), " ").trim()

        /**
         * Why a page looks like online gambling, or an empty list. Any one of: the scanner's category, a
         * gambling word in the title, three different gambling words in the page's text and meta tags,
         * or two different gambling hosts among those it loads or links to.
         */
        fun gamblingSigns(
            title: String?, dom: String?, hosts: List<String>, links: List<String>, categories: List<String>, finalHost: String? = null,
            linkWords: List<String> = emptyList(),
        ): List<String> {
            val out = ArrayList<String>()
            // Where the page ended up (after redirects, including ones made by the page's own script).
            finalHost?.lowercase()?.let { h -> GAMBLING_HOST.find(h.substringBeforeLast('.'))?.let { out += "final:$h" } }
            categories.firstOrNull { "gambl" in it.lowercase() }?.let { out += "category:$it" }
            if (title != null) GAMBLING_TITLE.find(title)?.let { out += "title:${it.value}" }
            val text = (dom?.let { d -> visibleText(d) + " " + META_TEXT.findAll(d).joinToString(" ") { it.groupValues[1] } } ?: "") +
                " " + linkWords.joinToString(" ")
            val words = GAMBLING_WORDS.findAll(text).map { it.value.lowercase() }.toSet()
            if (words.size >= 3) out += (if (dom != null) "text:" else "links:") + words.take(4).joinToString(",")
            val gHosts = (hosts + links).map { it.lowercase() }.filter { GAMBLING_HOST.containsMatchIn(it) }
                .map { h -> h.substringAfter("://").substringBefore('/').ifEmpty { h } }.toSet()
            if (gHosts.size >= 2) out += "hosts:" + gHosts.take(3).joinToString(",")
            return out
        }

        /**
         * The scanner's category names for the site (e.g. "Gambling"). In domainCategories and urlCategories
         * an entry's "name" is a host or URL; the categories are in its content and inherited.content.
         */
        fun categoryNames(processors: JsonObject?): List<String> =
            listOf("domainCategories", "urlCategories").flatMap { k ->
                (processors?.obj(k)?.get("data") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.flatMap { e ->
                    listOfNotNull(e["content"], e.obj("inherited")?.get("content")).flatMap { c ->
                        (c as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("name") }
                    }
                }
            }.distinct()

        /** Words in a page title that mark an online-gambling site (Thai and the usual English ones). */
        private val GAMBLING_TITLE = Regex(
            "สล็อต|บาคาร่า|คาสิโน|แทงบอล|เว็บตรง|เครดิตฟรี|ฝากถอน|ฝาก-ถอน|หวยออนไลน์|แทงหวย|ยิงปลา|เดิมพัน|" +
                "(?i)\\b(casino|slots?|baccarat|sbobet|ufabet|pgslot|betflik|bet\\d{2,})\\b"
        )
        private val ID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
        private val json = Json { ignoreUnknownKeys = true }

        fun validId(s: String) = ID.matches(s)

        /** scheme://host[:port]/path: the query string and fragment (where personal tokens usually are) are cut. */
        fun shareableUrl(link: ParsedLink): String {
            val path = link.rest.substringBefore('#').substringBefore('?').ifEmpty { "/" }
            val port = link.port?.let { ":$it" } ?: ""
            return "${link.scheme}://${link.asciiHost}$port${if (path.startsWith("/")) path else "/$path"}"
        }

        private fun parse(bytes: ByteArray): JsonObject? = runCatching {
            val o = json.parseToJsonElement(bytes.decodeToString()) as JsonObject
            // The Cloudflare API wraps answers in {"result": ...} on some endpoints; v2 scan answers are bare.
            (o["result"] as? JsonObject)?.takeIf { "task" in it || "uuid" in it || "results" in it } ?: o
        }.getOrNull()

        private fun JsonObject.obj(k: String) = this[k] as? JsonObject
        private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    }
}

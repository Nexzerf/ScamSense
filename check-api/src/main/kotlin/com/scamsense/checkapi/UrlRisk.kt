package com.scamsense.checkapi

import com.scamsense.core.engine.SignalCategory
import com.scamsense.core.engine.UrlAnalyzer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Risk of one link, in layers, without opening it:
 *  1. structure: how the link is written (the app's own UrlAnalyzer rules, plus Public-Suffix,
 *     IDN and script checks), and the documented list of Thai official domains;
 *  2. feeds: exact matches in downloaded threat lists ([FeedStore]);
 *  3. destination: opening the page from the server. Not offered: see [DESTINATION_DISABLED].
 *
 * The SMS AI model is never used for a link alone.
 */
class UrlRiskService(
    private val feeds: FeedStore,
    private val official: OfficialDomains = OfficialDomains.load(),
    /** Domain registration date (RDAP); null = not asked (tests, or turned off). */
    private val domainAge: DomainAge? = null,
    private val clock: () -> java.time.Instant = java.time.Instant::now,
    /** Opening the page in Cloudflare's URL Scanner is offered (on the visitor's request only). */
    private val scanAvailable: Boolean = false,
    /** Follows known short links to their destination; null = not followed. */
    private val shortLinks: ShortLinks? = null,
    /** Google Safe Browsing by hash prefix; null = not asked. */
    private val safeBrowsing: SafeBrowsing? = null,
) {

    data class Evidence(val source: String, val kind: String, val code: String, val title: String, val detail: String, val weight: Int)

    data class Report(
        val verdict: String,
        val link: ParsedLink,
        val checks: Map<String, String>,
        val evidence: List<Evidence>,
        val advice: List<String>,
        val feedStatus: List<FeedStore.Status>,
        /** When the registrable domain was registered (RDAP), if asked and known. */
        val registered: java.time.Instant? = null,
        val ageDays: Long? = null,
        /** The confirmed official owner, if the host is on the verified list. */
        val officialOwner: String? = null,
        /** The short link this report's destination was reached from, and each redirect step. */
        val shortFrom: ParsedLink? = null,
        val shortHops: List<String> = emptyList(),
    )

    /**
     * A known short link is followed to where it really goes (its service is asked for the redirect, the
     * destination is never contacted) and the destination is checked in its place. If it can't be
     * followed, the short link itself is checked, with its "hides the destination" sign.
     */
    fun check(link: ParsedLink, inspectRequested: Boolean = false): Report {
        val expanded = shortLinks?.expand(link) ?: return checkOne(link, inspectRequested)
        val dest = (UrlInput.parse(expanded.finalUrl) as? LinkInput.Ok)?.link ?: return checkOne(link, inspectRequested)
        val r = checkOne(dest, inspectRequested)
        val note = Evidence("structure", "info", "short_link_expanded", "ลิงก์ย่อนี้พาไปที่ ${dest.displayHost}",
            "ระบบตามลิงก์ย่อ ${link.displayHost} ไปจนถึงปลายทางจริง แล้วตรวจที่ปลายทาง (${expanded.hops.size} ขั้น)", 0)
        return r.copy(evidence = listOf(note) + r.evidence, shortFrom = link, shortHops = expanded.hops)
    }

    private fun checkOne(link: ParsedLink, inspectRequested: Boolean): Report {
        val ev = ArrayList<Evidence>()

        // ---- layer 1: structure (the app's rules, as when a link is checked by itself)
        val forApp = UrlAnalyzer.ParsedUrl(link.input, if (link.schemeAssumed) null else link.scheme,
            if (link.ipLiteral) link.asciiHost else link.displayHost, link.rest, link.hasUserInfo)
        val app = UrlAnalyzer.analyze(forApp, standalone = true)
        val confusable = confusableScripts(link.displayHost)
        var appBlock = false
        for (s in app.signals) {
            // The app flags every non-ASCII host as a look-alike. A name in one script (e.g. Thai)
            // is not one; mixed confusable scripts are judged below instead.
            if (s.title == "ชื่อเว็บใช้ตัวอักษรหน้าตาคล้ายกัน") continue
            // "Known official site" and "unknown link" are re-judged with the documented list below.
            if (s.category == SignalCategory.INFO || s.title == "ลิงก์ที่ไม่รู้จัก") continue
            val code = APP_CODES[s.title] ?: when {
                s.title.startsWith("ชื่อเว็บปลอมเป็น") -> "brand_lookalike"
                s.title.startsWith("นามสกุลเว็บ") -> "risky_tld"
                else -> "app_rule"
            }
            if (code in BLOCKING_CODES) appBlock = true
            ev += Evidence("structure", "risk", code, s.title, s.detail, s.weight)
        }
        if (confusable) {
            ev += Evidence("structure", "risk", "mixed_scripts", "ชื่อเว็บปนตัวอักษรหลายภาษาที่หน้าตาคล้ายกัน",
                "ชื่อเว็บนี้ใช้ตัวอักษรจากหลายภาษาปนกัน (เช่น อังกฤษกับรัสเซีย) เพื่อให้ดูเหมือนเว็บจริง", 40)
        } else if (link.displayHost != link.asciiHost) {
            ev += Evidence("structure", "info", "idn", "ชื่อเว็บเป็นภาษาท้องถิ่น (IDN)",
                "ชื่อจริงที่ระบบใช้คือ ${link.asciiHost}", 0)
        }
        if (link.port != null && link.port !in setOf(80, 443)) {
            ev += Evidence("structure", "risk", "unusual_port", "ลิงก์ระบุพอร์ตพิเศษ :${link.port}",
                "เว็บของธนาคารและหน่วยงานใช้พอร์ตมาตรฐาน", 10)
        }
        if (link.schemeAssumed) {
            ev += Evidence("structure", "info", "scheme_assumed", "ไม่ได้ระบุ http/https",
                "ระบบอ่านเป็นลิงก์ https ตามปกติของเบราว์เซอร์", 0)
        }
        link.sharedPlatform?.let { p ->
            ev += Evidence("structure", "info", "shared_platform", "อยู่บนบริการที่ใครก็สร้างเว็บได้ ($p)",
                "ชื่อ $p เป็นของผู้ให้บริการ แต่เว็บ ${link.registrableDomain ?: link.asciiHost} สร้างโดยผู้ใช้คนใดก็ได้", 0)
        }
        val freeHost = link.sharedPlatform ?: extraFreeHost(link.asciiHost)
        brandElsewhere(link)?.let { b ->
            ev += Evidence("structure", "risk", "brand_elsewhere", "ใช้ชื่อ $b แต่ไม่ใช่เว็บของ $b",
                "ชื่อ $b อยู่ในชื่อเว็บ แต่เว็บนี้ (${link.registrableDomain ?: link.asciiHost}) ไม่ใช่โดเมนของ $b เว็บหลอกมักใส่ชื่อแบรนด์ดังเพื่อให้ดูน่าเชื่อ", 40)
        }
        if (freeHost != null && randomName(link.asciiHost, freeHost)) {
            ev += Evidence("structure", "risk", "random_name", "ชื่อเว็บเป็นตัวอักษรสุ่มบนบริการสร้างเว็บฟรี ($freeHost)",
                "เว็บหลอกจำนวนมากสร้างอัตโนมัติด้วยชื่อสุ่มแบบนี้ แล้วเปลี่ยนชื่อใหม่ทุกวัน เว็บจริงของธนาคารและหน่วยงานไม่ใช้ชื่อแบบนี้", 30)
        }
        if (freeHost != null) lureWord(link.asciiHost, freeHost)?.let { w ->
            ev += Evidence("structure", "risk", "lure_word", "ชื่อเว็บมีคำล่อ \"$w\" บนบริการสร้างเว็บฟรี",
                "คำอย่าง verify, login, account, wallet บนเว็บที่ใครก็สร้างได้ มักเป็นหน้าหลอกให้กรอกรหัส", 30)
        }
        gamblingWord(link)?.let { (w, inHost) ->
            ev += Evidence("structure", "risk", "gambling_name", "ชื่อเว็บหรือลิงก์เกี่ยวกับการพนัน ($w)",
                "เว็บพนันออนไลน์ผิดกฎหมายในไทย และมักโกงเงินหรือขโมยข้อมูลบัญชี", if (inHost) 30 else 20)
        }
        val off = if (link.ipLiteral || link.sharedPlatform != null) null else official.find(link.asciiHost)
        if (off != null) {
            val userContent = off.kind == "user-content"
            ev += Evidence("official", "info", if (userContent) "official_platform" else "official_domain",
                if (userContent) "เป็นเว็บของ ${off.owner} แต่มีเนื้อหาจากผู้ใช้อื่น" else "ตรงกับโดเมนทางการของ ${off.owner}",
                (if (userContent) "หน้าในเว็บนี้อาจเป็นของร้านค้าหรือบัญชีที่ใครก็สร้างได้ " else "") +
                    "ยังควรระวังถ้ามีคนส่งลิงก์มาให้กรอกรหัสหรือโอนเงิน " +
                    (if (off.rule == "suffix") "(ตามกฎการจดโดเมน .${off.name} ของ THNIC ตรวจเมื่อ ${off.checked})"
                     else "(ตรวจกับหน้าเว็บของ ${off.owner} เมื่อ ${off.checked})"), 0)
        }

        // ---- layer 2: feeds
        val feedCoverage = feeds.coverage()
        val asciiUrl = "${link.scheme}://${link.asciiHost}${link.port?.let { ":$it" } ?: ""}${link.rest}"
        val hits = feeds.match(asciiUrl)
        for (h in hits) {
            ev += Evidence("feed", "risk", if (h.threat == FeedStore.Threat.MALWARE) "feed_malware" else "feed_phishing",
                if (h.threat == FeedStore.Threat.MALWARE) "ลิงก์นี้อยู่ในรายการแจกมัลแวร์" else "ลิงก์นี้อยู่ในรายการเว็บหลอกขโมยข้อมูล",
                "พบตรงกันทั้งลิงก์ในรายการ ${h.source} (ข้อมูล ณ ${h.snapshotTime})", 100)
        }

        // Google Safe Browsing: only 4-byte hash prefixes of the link's expressions are sent.
        val sb = safeBrowsing?.check(link.asciiHost, link.rest)
        val sbThreats = (sb as? SafeBrowsing.Result.Checked)?.threats.orEmpty()
        if (SafeBrowsing.Threat.SOCIAL_ENGINEERING in sbThreats) {
            ev += Evidence("feed", "risk", "feed_phishing", "ลิงก์นี้อยู่ในรายการเว็บหลอกลวง",
                "พบในรายการเว็บหลอกขโมยข้อมูลของ Google Safe Browsing", 100)
        }
        if ((sbThreats - SafeBrowsing.Threat.SOCIAL_ENGINEERING).isNotEmpty()) {
            ev += Evidence("feed", "risk", "feed_malware", "ลิงก์นี้อยู่ในรายการเว็บแจกโปรแกรมอันตราย",
                "พบในรายการเว็บมัลแวร์หรือโปรแกรมไม่พึงประสงค์ของ Google Safe Browsing", 100)
        }
        val listsChecked = feedCoverage == "completed" || sb is SafeBrowsing.Result.Checked

        // ---- domain age (registry's RDAP): only for a domain someone registered for this site. Not for an IP,
        // a site on a shared platform (the platform's own age says nothing about it) or a confirmed official domain.
        val reg = link.registrableDomain
        var ageDays: Long? = null
        var registered: java.time.Instant? = null
        val ageCheck = when {
            domainAge == null -> "not_requested"
            link.ipLiteral || link.sharedPlatform != null || off != null || reg == null -> "not_applicable"
            else -> when (val r = domainAge.lookup(java.net.IDN.toASCII(reg))) {
                is DomainAge.Result.Registered -> {
                    val days = java.time.Duration.between(r.created, clock()).toDays().coerceAtLeast(0)
                    ageDays = days
                    registered = r.created
                    val since = r.created.toString().take(10)
                    if (days < NEW_DOMAIN_DAYS) {
                        ev += Evidence("registry", "risk", "domain_new", if (days == 0L) "โดเมนเพิ่งจดทะเบียนวันนี้" else "โดเมนเพิ่งจดทะเบียนเมื่อ $days วันก่อน",
                            "$reg จดทะเบียนเมื่อ $since เว็บหลอกส่วนใหญ่ใช้โดเมนที่เพิ่งจด ส่วนเว็บธนาคารและหน่วยงานใช้โดเมนเดิมมาหลายปี", 30)
                    } else {
                        ev += Evidence("registry", "info", "domain_age", "โดเมนจดทะเบียนมาแล้ว ${ageText(days)}",
                            "$reg จดทะเบียนเมื่อ $since (ข้อมูลจากผู้ดูแลทะเบียนโดเมน) โดเมนเก่าก็ถูกนำมาใช้หลอกได้ จึงเป็นเพียงหลักฐานหนึ่ง", 0)
                    }
                    "completed"
                }
                DomainAge.Result.NotRegistered -> {
                    ev += Evidence("registry", "info", "domain_unregistered", "ไม่พบชื่อโดเมนนี้ในทะเบียน",
                        "$reg ยังไม่มีใครจดทะเบียน ลิงก์นี้จึงเปิดไม่ได้ตอนนี้ แต่อาจถูกจดและนำมาใช้ภายหลัง", 0)
                    "completed"
                }
                is DomainAge.Result.Unavailable -> "unavailable"
            }
        }

        val risk = ev.filter { it.kind == "risk" }
        val structureScore = risk.filter { it.source == "structure" || it.source == "registry" }.sumOf { it.weight }
        val dangerous = hits.isNotEmpty() || sbThreats.isNotEmpty() || appBlock || confusable
        val verdict = when {
            dangerous -> "dangerous"
            structureScore >= 30 -> "suspicious"
            risk.isNotEmpty() -> "unknown"
            off != null && off.kind != "user-content" -> "no_known_risk"
            // A site anyone can make on a free host: not being on a list yet says little (its domain age
            // is the host's), so it stays "not enough information" and its page is opened.
            freeHost != null -> "unknown"
            listsChecked -> "no_known_risk"
            // Lists unavailable, but the domain has been registered for over a year and nothing else is wrong.
            (ageDays ?: 0) >= OLD_DOMAIN_DAYS -> "no_known_risk"
            else -> "unknown"
        }
        val checks = linkedMapOf(
            "structure" to "completed",
            "feeds" to if (listsChecked) "completed" else feedCoverage,
            "domainAge" to ageCheck,
            "destination" to when { scanAvailable -> "available"; inspectRequested -> "disabled"; else -> "not_requested" },
        )
        return Report(verdict, link, checks, ev, advice(verdict), feeds.status(), registered, ageDays, off?.owner)
    }

    private fun advice(verdict: String): List<String> = when (verdict) {
        "dangerous" -> listOf("อย่าเปิดลิงก์นี้ และอย่ากรอกรหัส OTP รหัสผ่าน หรือข้อมูลบัตร",
            "ถ้ากรอกข้อมูลไปแล้ว โทรหาธนาคารตามเบอร์หลังบัตรทันที หรือสายด่วน 1441")
        "suspicious" -> listOf("อย่าเพิ่งเปิดลิงก์นี้ ตรวจสอบกับหน่วยงานผ่านช่องทางทางการก่อน",
            "พิมพ์ชื่อเว็บทางการเองหรือใช้แอปทางการแทนการกดลิงก์ที่ส่งมา")
        "no_known_risk" -> listOf("ยังไม่พบสัญญาณเสี่ยงจากรายการที่ตรวจได้ แต่ไม่ได้รับรองว่าปลอดภัย",
            "ถ้ามีคนส่งลิงก์มาให้กรอกรหัสหรือโอนเงิน ให้ตรวจสอบกับหน่วยงานผ่านช่องทางทางการก่อน")
        else -> listOf("ข้อมูลไม่เพียงพอที่จะบอกว่าลิงก์นี้ปลอดภัยหรือไม่",
            "อย่ากรอกรหัส OTP หรือรหัสผ่าน ตรวจสอบกับหน่วยงานผ่านช่องทางทางการก่อน")
    }

    private fun ageText(days: Long): String = when {
        days >= 730 -> "${days / 365} ปี"
        days >= 60 -> "${days / 30} เดือน"
        else -> "$days วัน"
    }

    companion object {
        /**
         * Online-gambling words in a site's name or path (whole parts of the name, so "alphabet" is not
         * "bet"). Brands and game names seen in Thai gambling spam; the app's message rule has the Thai words.
         */
        private val GAMBLING = Regex(
            "(?<![a-z])(slots?|pgslot|superslot|casino|baccarat|bacarat|sagame|sexygame|sbobet|ufabet|ufa\\d+|betflik|betflix|" +
                "jili|joker\\d*|lotto|huay|gclub|fun88|w88|dafabet|m88|bk8|lsm99|kingkong\\d*|" +
                "bet\\d+|\\d+bet|bet)(?![a-z])"
        )

        fun gamblingWord(link: ParsedLink): Pair<String, Boolean>? {
            val name = link.asciiHost.substringBeforeLast('.').lowercase()
            GAMBLING.find(name)?.let { return it.value to true }
            val path = link.rest.substringBefore('?').lowercase()
            return GAMBLING.find(path)?.let { it.value to false }
        }

        /**
         * Brands phishing pages borrow (OpenPhish and research sets), with the domains they really use.
         * "*" = the brand's own name under any country domain (amazon.co.jp, google.co.th). Short
         * words that are also ordinary names (ups, att, meta) are left out: they matched real sites.
         */
        private val BRANDS: Map<String, Set<String>> = mapOf(
            "roblox" to setOf("roblox.com"), "binance" to setOf("binance.com"), "paypal" to setOf("paypal.com", "paypal.me"),
            "apple" to setOf("apple.com"), "icloud" to setOf("icloud.com"), "microsoft" to setOf("microsoft.com"),
            "office365" to emptySet(), "outlook" to setOf("outlook.com", "live.com"), "netflix" to setOf("netflix.com"),
            "amazon" to setOf("*"), "facebook" to setOf("facebook.com", "fb.com"), "instagram" to setOf("instagram.com"),
            "whatsapp" to setOf("whatsapp.com", "whatsapp.net"), "google" to setOf("*"), "metamask" to setOf("metamask.io"),
            "coinbase" to setOf("coinbase.com"), "steam" to setOf("steampowered.com", "steamcommunity.com"), "adobe" to setOf("adobe.com"),
            "dhl" to setOf("*"), "fedex" to setOf("fedex.com"), "usps" to setOf("usps.com"), "docusign" to setOf("docusign.com", "docusign.net"),
            "dropbox" to setOf("dropbox.com"), "linkedin" to setOf("linkedin.com"), "telegram" to setOf("telegram.org"),
            "tiktok" to setOf("tiktok.com"), "shopee" to setOf("*"), "lazada" to setOf("*"), "chase" to setOf("chase.com"),
            "wellsfargo" to setOf("wellsfargo.com"), "onedrive" to emptySet(), "sharepoint" to setOf("sharepoint.com"),
            "ebay" to setOf("*"), "spotify" to setOf("spotify.com"), "yahoo" to setOf("*"), "trezor" to setOf("trezor.io"),
            "opensea" to setOf("opensea.io"), "uniswap" to setOf("uniswap.org"), "walmart" to setOf("*"), "xfinity" to setOf("xfinity.com"),
            "comcast" to setOf("comcast.com", "comcast.net"), "kucoin" to setOf("kucoin.com"), "okx" to setOf("okx.com"),
            "bybit" to setOf("bybit.com"), "bitget" to setOf("bitget.com"), "blockchain" to setOf("blockchain.com"), "gmail" to emptySet(),
            "zoom" to setOf("zoom.us", "zoom.com"), "discord" to setOf("discord.com", "discord.gg", "discordapp.com"), "webmail" to emptySet(),
            "mygov" to emptySet(), "royalmail" to setOf("royalmail.com"), "evri" to setOf("evri.com"), "hsbc" to setOf("*"),
            "santander" to setOf("*"), "barclays" to setOf("*"), "stripe" to setOf("stripe.com"),
        )

        /** A brand's name as a whole part of the host on a domain that is not the brand's. */
        fun brandElsewhere(link: ParsedLink): String? {
            if (link.ipLiteral) return null
            val host = link.asciiHost.lowercase()
            val reg = link.registrableDomain?.lowercase() ?: return null
            for (t in host.split('.', '-')) {
                val own = BRANDS[t] ?: continue
                if (reg in own) continue
                // Any country domain of a "*" brand, but not a site someone made on a free host.
                if ("*" in own && link.sharedPlatform == null && reg.substringBefore('.') == t) continue
                if (host == "sites.google.com" || host.endsWith(".sites.google.com")) continue
                return t
            }
            return null
        }

        /** Free hosting not marked as such in the Public Suffix List, seen serving phishing pages. */
        private val EXTRA_FREE_HOSTS = listOf("freehosting.dev", "craftum.io", "backblazeb2.com", "000webhostapp.com", "azurefd.net",
            "weebly.com", "wixsite.com", "wordpress.com", "godaddysites.com", "square.site", "jimdosite.com", "mystrikingly.com")

        fun extraFreeHost(host: String): String? = EXTRA_FREE_HOSTS.firstOrNull { host == it || host.endsWith(".$it") }

        /** The user's own part of a free-host name: "abc-123" of "abc-123.pages.dev". */
        private fun ownLabel(host: String, freeHost: String): String =
            if (host.length > freeHost.length + 1) host.dropLast(freeHost.length + 1).substringAfterLast('.') else ""

        /** A machine-made name: three or more parts with digits in two, or a long run of letters and digits. */
        fun randomName(host: String, freeHost: String): Boolean {
            val sub = ownLabel(host.lowercase(), freeHost)
            val parts = sub.split('-')
            val withDigits = parts.count { p -> p.any(Char::isDigit) }
            val consonants = parts.any { CONSONANT_RUN.containsMatchIn(it) }
            return (parts.size >= 3 && withDigits >= 2) || (sub.length >= 16 && sub.count(Char::isDigit) >= 3 && consonants)
        }
        private val CONSONANT_RUN = Regex("[bcdfghjklmnpqrstvwxz]{5,}")

        /** Words that lure people into typing a password, in the user's part of a free-host name. */
        private val LURE = setOf("verify", "verification", "verified", "secure", "security", "login", "signin", "logon", "account",
            "accounts", "update", "confirm", "appeal", "appeals", "recovery", "recover", "wallet", "unlock", "suspended", "suspend",
            "compliance", "billing", "refund", "claim", "reward", "rewards", "airdrop", "giveaway", "helpdesk", "restore", "validate",
            "validation", "support", "service", "webmail", "invoice", "payment", "password", "reactivate", "alert", "notice")

        fun lureWord(host: String, freeHost: String): String? {
            val h = host.lowercase()
            if (h.length <= freeHost.length + 1) return null
            return h.dropLast(freeHost.length + 1).split('.', '-').filter { it in LURE }.minOrNull()
        }

        /** Younger than this: a risk signal strong enough on its own for "suspicious". */
        const val NEW_DOMAIN_DAYS = 30L
        const val OLD_DOMAIN_DAYS = 365L

        const val DESTINATION_DISABLED =
            "การเปิดหน้าเว็บปลายทางปิดไว้ที่เซิร์ฟเวอร์ เพราะบริการฟรีที่ใช้อยู่ไม่มีวิธีแยกเครือข่ายที่รับประกันได้"

        /** The app's rule titles, as stable codes for the website. */
        private val APP_CODES = mapOf(
            "ลิงก์มีเครื่องหมาย @ หลอกตา" to "userinfo",
            "ลิงก์เป็นตัวเลข ไม่มีชื่อเว็บ" to "ip_address",
            "ลิงก์ย่อ ซ่อนปลายทางจริง" to "shortener",
            "ลิงก์หน้าตาแบบลิงก์ย่อ ซ่อนปลายทางจริง" to "looks_shortened",
            "ลิงก์ไม่เข้ารหัส (http)" to "http",
            "ลิงก์ดาวน์โหลดแอปนอก Play Store (.apk)" to "apk",
            "ชื่อเว็บยาวซ้อนกันหลายชั้น" to "deep_subdomains",
            "ชื่อเว็บมีตัวเลขปนจำนวนมาก" to "many_digits",
            "ลิงก์ชวนเพิ่มเพื่อนใน LINE" to "line_invite",
        )
        private val BLOCKING_CODES = setOf("apk", "brand_lookalike")

        /** A label that mixes letters of scripts that look alike (Latin with Cyrillic or Greek, …). */
        fun confusableScripts(host: String): Boolean {
            val confusable = setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.CYRILLIC,
                Character.UnicodeScript.GREEK, Character.UnicodeScript.ARMENIAN, Character.UnicodeScript.CHEROKEE)
            return host.split('.').any { label ->
                val scripts = label.codePoints().toArray().filter { Character.isLetter(it) }
                    .map { Character.UnicodeScript.of(it) }.toSet()
                scripts.size > 1 && scripts.count { it in confusable } >= 2 ||
                    // A whole label in Cyrillic or Greek letters that all have Latin look-alikes ("аррӏе").
                    scripts.size == 1 && scripts.first() in setOf(Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.GREEK) &&
                    label.all { it in LATIN_LOOKALIKES }
            }
        }
        private const val LATIN_LOOKALIKES = "аеорсухіјѕԁԛԝӏһкмнтвαορτυνκιεχ"
    }
}

/**
 * The documented list in resources/official-domains.tsv. Only rows marked verified (the organisation's own
 * page, or the registry's rules, were checked on the date given) are used; the others are kept for re-checking.
 */
class OfficialDomains(rows: List<Row>) {
    data class Row(val rule: String, val name: String, val owner: String, val kind: String, val source: String, val checked: String, val verified: Boolean)

    private val rows = rows.filter { it.verified }

    fun find(asciiHost: String): Row? = rows.firstOrNull { r ->
        when (r.rule) {
            "suffix" -> asciiHost.endsWith(".${r.name}")
            else -> asciiHost == r.name || asciiHost.endsWith(".${r.name}")
        }
    }

    companion object {
        fun load(): OfficialDomains {
            val text = OfficialDomains::class.java.getResourceAsStream("/official-domains.tsv")!!.bufferedReader(Charsets.UTF_8).readText()
            return OfficialDomains(text.lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { l ->
                val p = l.split('\t')
                Row(p[0], p[1], p[2], p[3], p[5], p[6], p[7] == "yes")
            })
        }
    }
}

fun UrlRiskService.Report.toJson(engine: String): JsonElement = buildJsonObject {
    put("verdict", verdict)
    put("score", JsonNull) // not calibrated: no number is shown as a probability
    put("displayHost", link.displayHost)
    put("asciiHost", link.asciiHost)
    put("registrableDomain", link.registrableDomain?.let(::JsonPrimitive) ?: JsonNull)
    put("sharedPlatform", link.sharedPlatform?.let(::JsonPrimitive) ?: JsonNull)
    put("schemeAssumed", link.schemeAssumed)
    put("scheme", link.scheme)
    put("path", link.rest.substringBefore('#').take(300))
    if (registered != null) putJsonObject("domain") {
        put("registered", registered.toString().take(10))
        put("ageDays", ageDays)
    }
    officialOwner?.let { put("officialOwner", it) }
    shortFrom?.let { s ->
        putJsonObject("shortLink") {
            put("from", "${s.displayHost}${s.rest.substringBefore('?').substringBefore('#')}")
            put("steps", shortHops.size)
        }
        // What to open when the visitor asks to see the page: the destination, not the short link.
        put("scanUrl", "${link.scheme}://${link.asciiHost}${link.port?.let { ":$it" } ?: ""}${link.rest.substringBefore('#').ifEmpty { "/" }}")
    }
    putJsonObject("checks") { checks.forEach { (k, v) -> put(k, v) } }
    if (checks["destination"] == "disabled") put("destinationNote", UrlRiskService.DESTINATION_DISABLED)
    putJsonArray("evidence") {
        for (e in evidence) add(buildJsonObject {
            put("source", e.source); put("kind", e.kind); put("code", e.code)
            put("title", e.title); put("detail", e.detail)
        })
    }
    putJsonArray("advice") { advice.forEach { add(JsonPrimitive(it)) } }
    putJsonArray("feeds") {
        for (f in feedStatus) add(buildJsonObject {
            put("name", f.name); put("state", f.state); put("entries", f.entries)
            put("snapshot", f.snapshotTime?.toString()?.let(::JsonPrimitive) ?: JsonNull)
        })
    }
    put("engineVersion", engine)
}

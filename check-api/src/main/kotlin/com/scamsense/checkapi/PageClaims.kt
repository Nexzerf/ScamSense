package com.scamsense.checkapi

import com.scamsense.core.engine.KnowledgeBase

/**
 * Reads an opened page's own title for a claim to be someone it is not: "KBank - เข้าสู่ระบบ" on a
 * domain registered last week. Unlike a list or the scanner's verdict, this needs nobody to have
 * reported the site first.
 *
 * All three must hold, because news, blogs and shops name banks and brands all day:
 *  1. the title names a brand or agency, and the page is not on that organisation's domain;
 *  2. the site is new (under [NEW_DAYS]), or on a free host, or its age is unknown and its TLD is one
 *     scammers favour. A bank's subsidiaries, partners and the press are on older domains;
 *  3. the title acts like the organisation (log in, verify, official notice, loan application), or is
 *     little more than its name. Titles that read as an article or a practice project are left alone.
 */
object PageClaims {
    const val NEW_DAYS = 365L

    private class Brand(val name: String, words: String, val domains: Set<String>) {
        /** Latin words match whole words only; Thai is written without spaces. */
        val regex = Regex(words.split('|').joinToString("|") { w ->
            if (w.first().code < 128) "(?<![a-z0-9])(?:$w)(?![a-z0-9])" else w
        }, RegexOption.IGNORE_CASE)
    }

    private fun b(name: String, words: String, vararg domains: String) = Brand(name, words, domains.toSet())

    private val BRANDS = listOf(
        b("ธนาคารกสิกรไทย", "กสิกรไทย|สินเชื่อกสิกร|kbank|kasikorn ?bank|k plus", "kasikornbank.com", "kbank.co.th"),
        b("ธนาคารไทยพาณิชย์", "ไทยพาณิชย์|scb|scb easy", "scb.co.th", "scbeasy.com", "scbx.com"),
        b("ธนาคารกรุงไทย", "กรุงไทย|เป๋าตัง|krungthai", "krungthai.com", "ktb.co.th"),
        b("ธนาคารกรุงเทพ", "ธนาคารกรุงเทพ(?!ฯ|มหานคร)|bangkok bank|bualuang", "bangkokbank.com"),
        b("ธนาคารกรุงศรี", "ธนาคารกรุงศรี|กรุงศรีออนไลน์|สินเชื่อกรุงศรี|krungsri", "krungsri.com"),
        b("ธนาคารทีทีบี", "ทีทีบี|ทหารไทยธนชาต|ttb|ttb touch", "ttbbank.com"),
        b("ธนาคารออมสิน", "ออมสิน|mymo", "gsb.or.th"),
        b("ธ.ก.ส.", "ธ\\.ก\\.ส|ธกส|baac", "baac.or.th"),
        b("ไปรษณีย์ไทย", "ไปรษณีย์ไทย|thailand post|thailandpost", "thailandpost.co.th", "thailandpost.com"),
        b("Flash Express", "แฟลช ?เอ็กซ์เพรส|flash express", "flashexpress.co.th", "flashexpress.com"),
        b("การไฟฟ้าส่วนภูมิภาค", "การไฟฟ้าส่วนภูมิภาค|pea smart plus", "pea.co.th"),
        b("การไฟฟ้านครหลวง", "การไฟฟ้านครหลวง|mea smart life", "mea.or.th"),
        b("กรมสรรพากร", "กรมสรรพากร|สรรพากร", "rd.go.th"),
        b("สำนักงานประกันสังคม", "ประกันสังคม", "sso.go.th"),
        b("กรมที่ดิน", "กรมที่ดิน", "dol.go.th"),
        b("กรมสอบสวนคดีพิเศษ", "กรมสอบสวนคดีพิเศษ", "dsi.go.th"),
        b("สำนักงานตำรวจแห่งชาติ", "สำนักงานตำรวจแห่งชาติ|ตำรวจไซเบอร์|แจ้งความออนไลน์", "royalthaipolice.go.th", "police.go.th", "thaipoliceonline.go.th"),
        b("ตลาดหลักทรัพย์แห่งประเทศไทย", "ตลาดหลักทรัพย์แห่งประเทศไทย", "set.or.th"),
        b("ก.ล.ต.", "ก\\.ล\\.ต", "sec.or.th"),
        b("AIS", "ais|myais", "ais.th", "ais.co.th"),
        b("True", "true ?money|ทรูมันนี่|true ?iservice", "true.th", "truecorp.co.th", "truemoney.com"),
        b("Shopee", "shopee|ช้อปปี้", "shopee.co.th", "shopee.com"),
        b("Lazada", "lazada|ลาซาด้า", "lazada.co.th", "lazada.com"),
        b("LINE", "line login|line account|line official|บัญชี ?line", "line.me", "line.biz", "linecorp.com"),
        b("Facebook", "facebook|meta business|meta verified|meta security|meta support|meta for business", "facebook.com", "fb.com", "meta.com", "messenger.com"),
        b("Instagram", "instagram", "instagram.com"),
        b("WhatsApp", "whatsapp", "whatsapp.com"),
        b("Telegram", "telegram", "telegram.org", "t.me"),
        b("TikTok", "tiktok", "tiktok.com"),
        b("Google", "google account|google drive|google docs|gmail", "google.com", "gmail.com"),
        b("Microsoft", "microsoft|outlook|office ?365|onedrive|sharepoint", "microsoft.com", "live.com", "office.com", "outlook.com", "microsoftonline.com", "sharepoint.com", "office365.com"),
        b("Apple", "apple id|icloud|apple", "apple.com", "icloud.com"),
        b("PayPal", "paypal", "paypal.com"),
        b("Netflix", "netflix", "netflix.com"),
        b("Amazon", "amazon", "amazon.com", "amazon.co.jp", "amazon.co.uk", "amazon.de", "amazon.sg"),
        b("Binance", "binance", "binance.com"),
        b("Coinbase", "coinbase", "coinbase.com"),
        b("MetaMask", "metamask", "metamask.io"),
        b("Trezor", "trezor", "trezor.io"),
        b("Roblox", "roblox", "roblox.com"),
        b("Steam", "steam community|steamcommunity", "steamcommunity.com", "steampowered.com"),
        b("DHL", "dhl", "dhl.com", "dhl.de"),
        b("FedEx", "fedex", "fedex.com"),
        b("USPS", "usps", "usps.com"),
        b("Adobe", "adobe", "adobe.com"),
        b("DocuSign", "docusign", "docusign.com", "docusign.net"),
        b("Dropbox", "dropbox", "dropbox.com"),
    )

    /** What the organisation itself would put in a title, and a page about it would not. */
    private val ACTS = Regex(
        "เข้าสู่ระบบ|ลงชื่อเข้าใช้|ยืนยันตัวตน|ยืนยันข้อมูล|ยืนยันบัญชี|ลงทะเบียน|รับสิทธิ|อัปเดตข้อมูล|อัพเดทข้อมูล|บัญชีถูกระงับ|ระงับบัญชี|" +
            "ปลดล็อก|คืนเงิน|ติดตามพัสดุ|ชำระเงิน|ชำระค่า|สินเชื่อ|เงินกู้|กู้เงิน|สมัคร|ศูนย์ช่วยเหลือ|" +
            "\\b(log ?in|sign ?in|sign ?on|verify|verified|verification|accounts?|secure|security|support|help ?cent(er|re)|appeals?|notice|official|" +
            "privacy cent(er|re)|business|confirm|update|wallet|claim|rewards?|refund|recover(y)?|suspended|tracking|payment|invoice|shared (file|document))\\b",
        RegexOption.IGNORE_CASE,
    )

    /** An article, a comparison or a practice project, not a page acting as the brand. */
    private val ABOUT = Regex(
        "วิธี|ขั้นตอน|รีวิว|ข่าว|เปรียบเทียบ|คืออะไร|ดีไหม|เตือนภัย|ระวัง|มิจฉาชีพ|หลอก|พันทิป|แนะนำ|" +
            "\\b(how to|reviews?|news|guides?|blog|tutorial|clone|demo|template|redesign|case study|portfolio|wiki|vs|what is|alternatives?|scam|course|api|docs|github)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** Little more than the brand's name: this many other letters at most. */
    private const val MAX_REST = 6
    /** A login or notice title is short; longer ones are sentences from articles. */
    private const val MAX_ACT_REST = 45

    /** The scanner was shown a bot check, not the page: nothing was seen, so nothing is known. */
    private val BOT_CHECK = Regex("^(just a moment|one moment, please|รอสักครู่|attention required|checking your browser|verifying you are human|access denied|ddos-guard|error: the request could not be satisfied)", RegexOption.IGNORE_CASE)
    fun isBotCheck(title: String?): Boolean = title != null && BOT_CHECK.containsMatchIn(title.trim())

    /** The hosting company replaced the page with its own phishing warning. */
    private val TAKEN_DOWN = Regex("^suspected phishing( site)? \\| cloudflare$", RegexOption.IGNORE_CASE)
    fun isTakenDown(title: String?): Boolean = title != null && TAKEN_DOWN.matches(title.trim())

    private val official by lazy { OfficialDomains.load() }

    /**
     * The organisation the page at [finalUrl] poses as, or null. [ageDays] gives a registrable
     * domain's age (null = not known) and is asked only when the title names a brand.
     */
    fun impersonates(title: String?, finalUrl: String?, ageDays: (String) -> Long?): String? {
        val t = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val named = BRANDS.filter { it.regex.containsMatchIn(t) }
        if (named.isEmpty() || ABOUT.containsMatchIn(t)) return null
        val link = (finalUrl?.let(UrlInput::parse) as? LinkInput.Ok)?.link ?: return null
        val host = link.asciiHost.lowercase()
        // On the site of any organisation it names, or a confirmed official one: that is them.
        if (named.any { b -> b.domains.any { host == it || host.endsWith(".$it") } }) return null
        if (link.sharedPlatform == null && official.find(host) != null) return null

        val rest = named.fold(t) { s, b -> b.regex.replace(s, "") }.count { it.isLetter() }
        if (rest > (if (ACTS.containsMatchIn(t)) MAX_ACT_REST else MAX_REST)) return null

        val reg = link.registrableDomain
        val fresh = link.ipLiteral || link.sharedPlatform != null || UrlRiskService.extraFreeHost(host) != null ||
            when (val age = reg?.let(ageDays)) {
                null -> host.substringAfterLast('.') in KnowledgeBase.suspiciousTlds
                else -> age < NEW_DAYS
            }
        return if (fresh) named.first().name else null
    }
}

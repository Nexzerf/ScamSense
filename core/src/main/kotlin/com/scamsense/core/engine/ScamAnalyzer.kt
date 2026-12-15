package com.scamsense.core.engine

import com.scamsense.core.ai.MessageModel

/**
 * Entry point of the detection engine. Pure Kotlin (no Android APIs) so it is fast to
 * unit-test and safe to run on a background dispatcher. Thread-safe: all state is
 * immutable after construction.
 *
 * Scoring:
 *  1. Every signal carries a weight; the score is the clamped sum (0..100).
 *  2. Dangerous combinations add a bonus (e.g. asking for an OTP *and* urging haste).
 *  3. Some combinations mean "block" (stop, do not follow the message) and force the
 *     score to at least [BLOCK_FLOOR].
 */
class ScamAnalyzer(
    private val keywordEngine: KeywordEngine = KeywordEngine(KnowledgeBase.rules),
    private val similarityEngine: SimilarityEngine = SimilarityEngine(KnowledgeBase.templates),
    private val clock: () -> Long = System::currentTimeMillis,
    /** Optional learned model for messages (downloaded later, so looked up on every check). */
    private val messageModel: () -> MessageModel? = { null },
) {

    /**
     * Runs a throw-away analysis so class loading / JIT happens during the loading screen.
     * Checked as a link, which runs the same rules but not the (slow to load) message model.
     */
    fun warmUp() {
        analyze(CheckType.LINK, "บัญชีของคุณถูกระงับ กรุณากรอกรหัส OTP ที่ https://example.xyz ด่วน 0812345678")
    }

    /**
     * @param speech true for speech-recognition transcripts: enables sound-alike matching.
     * @param conversation the recent lines of a phone call (with [speech]): also asks the
     *   model's call head, when the downloaded model has one.
     */
    fun analyze(
        type: CheckType, rawInput: String, rules: UserRules = UserRules(), speech: Boolean = false,
        conversation: Boolean = false,
    ): AnalysisOutcome {
        val input = TextNormalizer.sanitizeInput(rawInput)
        val started = System.nanoTime()
        return when (type) {
            CheckType.MESSAGE -> {
                if (TextNormalizer.compact(TextNormalizer.normalize(input)).length < 2) {
                    AnalysisOutcome.Invalid("กรุณาพิมพ์ วาง หรือพูดข้อความที่ต้องการตรวจ")
                } else {
                    AnalysisOutcome.Success(analyzeText(type, input, rules, started, speech, conversation))
                }
            }
            CheckType.LINK -> {
                if (UrlAnalyzer.extract(input).isEmpty()) {
                    AnalysisOutcome.Invalid("ไม่พบลิงก์ในข้อความ ลองวางลิงก์ เช่น https://example.com")
                } else {
                    AnalysisOutcome.Success(analyzeText(type, input, rules, started))
                }
            }
            CheckType.PHONE -> {
                val phones = PhoneAnalyzer.extract(input, minDigits = 3)
                if (phones.isEmpty()) {
                    AnalysisOutcome.Invalid("ไม่พบเบอร์โทร กรุณาพิมพ์เบอร์ เช่น 081-234-5678")
                } else {
                    AnalysisOutcome.Success(analyzePhones(input, phones, rules, started))
                }
            }
            CheckType.TRANSACTION ->
                AnalysisOutcome.Invalid("กรุณาใช้หน้าตรวจการโอนเงิน")
        }
    }

    // ------------------------------------------------------------------ text / links

    private fun analyzeText(
        type: CheckType, input: String, rules: UserRules, started: Long, speech: Boolean = false, conversation: Boolean = false,
    ): RiskResult {
        val ctx = TextContext(input, speech)
        val signals = mutableListOf<RiskSignal>()
        var block = false

        // 1) Keyword rules
        val allHits = keywordEngine.match(ctx)
        val notice = if (type == CheckType.MESSAGE && !speech) officialNotice(ctx, allHits.map { it.rule.id }.toSet()) else null
        val hits = allHits.filter { hit ->
            when {
                // A warning from an agency names the very tricks it warns about.
                notice == Notice.WARNING -> false
                notice == Notice.DEPOSIT -> hit.rule.id !in DEPOSIT_MUTED
                // "นำจ่ายให้ผู้รับภายในวันนี้": a delivery time, not a deadline.
                hit.rule.id == "urgency" && hit.matchedTerm == "ภายในวันนี้" ->
                    !(DELIVERY_ETA.containsMatchIn(ctx.compact) && UrlAnalyzer.extract(input).isEmpty())
                else -> true
            }
        }
        val hitIds = hits.map { it.rule.id }.toMutableSet()
        val otpNotice = isGenuineOtpNotice(ctx)
        if (notice != null) {
            signals += RiskSignal(
                SignalCategory.INFO,
                if (notice == Notice.WARNING) "ดูเหมือนข้อความเตือนภัยจากหน่วยงาน" else "ดูเหมือนข้อความแจ้งเงินเข้าบัญชี",
                "ไม่มีลิงก์หรือเบอร์ให้ติดต่อกลับ ถ้าไม่แน่ใจให้ตรวจกับหน่วยงานหรือธนาคารด้วยตัวเอง", 0,
            )
        }
        for (hit in hits) {
            // A real bank OTP SMS mentions "OTP" but tells you NOT to share it.
            if (otpNotice && hit.rule.id == KnowledgeBase.CREDENTIALS_RULE) {
                hitIds.remove(hit.rule.id)
                continue
            }
            signals += RiskSignal(hit.rule.category, hit.rule.title, hit.rule.detail, hit.rule.weight, "พบคำว่า \"${hit.matchedTerm}\"")
        }
        if (otpNotice) {
            signals += RiskSignal(
                SignalCategory.INFO, "ดูเหมือนข้อความแจ้งรหัส OTP จากระบบ",
                "ข้อความลักษณะนี้มักมาจากธนาคารจริง แต่ห้ามบอกรหัสนี้กับใครเด็ดขาด แม้จะอ้างว่าเป็นเจ้าหน้าที่",
                0,
            )
        }

        // 2) User-defined block words
        val custom = keywordEngine.matchCustom(ctx, rules.customBlockWords)
        if (custom.isNotEmpty()) {
            signals += RiskSignal(
                SignalCategory.CUSTOM, "พบคำที่คุณตั้งให้บล็อก",
                "ข้อความนี้มีคำที่คุณหรือผู้ดูแลตั้งไว้ว่าอันตราย", 45,
                custom.joinToString(", ") { "\"$it\"" },
            )
            block = true
        }

        // 3) Similarity to known scam scripts
        val match = if (notice == Notice.WARNING) null else similarityEngine.bestMatch(ctx.compact)
        var scamType: String? = null
        if (match != null) {
            val pct = (match.similarity * 100).toInt()
            val weight = when {
                match.similarity >= SIM_HIGH -> 35
                match.similarity >= SIM_MEDIUM -> 22
                match.similarity >= SIM_LOW -> 10
                else -> 0
            }
            if (weight > 0) {
                scamType = match.template.scamType
                signals += RiskSignal(
                    SignalCategory.SIMILAR_SCAM,
                    "ข้อความคล้ายกลโกง \"${match.template.scamType}\"",
                    "เนื้อหาคล้ายข้อความหลอกลวงที่เคยพบ ประมาณ $pct% แม้คำจะไม่ตรงกันทุกคำ",
                    weight,
                )
            }
        }

        // 4) Links found in the text
        val urls = UrlAnalyzer.extract(input)
        for (u in urls) {
            val a = UrlAnalyzer.analyze(u, standalone = type == CheckType.LINK)
            signals += a.signals
            block = block || a.block
        }

        // 5) Phone numbers found in the text (only strong warnings)
        val phones = PhoneAnalyzer.extract(input, minDigits = 9)
        for (p in phones) {
            val a = PhoneAnalyzer.analyze(p, rules.blockedNumbers, fromMessage = true)
            signals += a.signals
            block = block || a.block
        }

        // 6) Combinations
        val hasCredentials = KnowledgeBase.CREDENTIALS_RULE in hitIds
        if (hasCredentials && (hitIds.any { it in KnowledgeBase.blockPartners } || urls.isNotEmpty())) {
            signals += RiskSignal(SignalCategory.SENSITIVE_INFO, "ขอรหัสลับร่วมกับการเร่งหรือส่งลิงก์",
                "นี่คือรูปแบบหลอกขโมยบัญชีที่ชัดเจน ห้ามกรอกหรือบอกรหัสใด ๆ", 20)
            block = true
        }
        if (hitIds.any { it in KnowledgeBase.alwaysBlockRules }) block = true
        if ("threat_legal" in hitIds && "authority" in hitIds) {
            signals += RiskSignal(SignalCategory.THREAT, "อ้างเจ้าหน้าที่ร่วมกับการข่มขู่",
                "รูปแบบเดียวกับแก๊งคอลเซ็นเตอร์ ให้วางสายและโทร 1441 เพื่อขอคำปรึกษา", 15)
        }
        if ("identity" in hitIds && (hitIds.any { it in KnowledgeBase.blockPartners } || urls.isNotEmpty())) {
            signals += RiskSignal(SignalCategory.SENSITIVE_INFO, "ขอข้อมูลส่วนตัวพร้อมเร่งรัดหรือส่งลิงก์",
                "อย่าส่งข้อมูลบัตรประชาชนหรือเลขบัญชีให้ใครทางข้อความ", 10)
        }
        if ("screen_share" in hitIds &&
            (hitIds.any { it in SCREEN_SHARE_PARTNERS } || SCREEN_SHARE_CONTEXT.any { ctx.compact.contains(it) })
        ) {
            signals += RiskSignal(SignalCategory.REMOTE_ACCESS, "ให้แชร์หน้าจอร่วมกับเรื่องเงินหรือธนาคาร",
                "มิจฉาชีพใช้การแชร์หน้าจอดูรหัสและยอดเงินขณะคุณเปิดแอปธนาคาร ให้หยุดแชร์ทันที", 20)
            block = true
        }
        if ("approve_in_bank_app" in hitIds &&
            (hitIds.any { it in APPROVE_PARTNERS } || APPROVE_CONTEXT.any { ctx.compact.contains(it) })
        ) {
            signals += RiskSignal(SignalCategory.ACTION, "ให้กดยืนยันในแอปธนาคารเพื่อ \"คืนเงิน\" หรือ \"ยกเลิก\"",
                "การกดยืนยันคือการอนุมัติให้เงินออกจากบัญชีของคุณเอง", 20)
            block = true
        }
        val claimsOfficial = hitIds.any { it in OFFICIAL_CLAIM }
        if (claimsOfficial && hitIds.any { it in setOf("money_transfer", "pay_to_withdraw") }) {
            signals += RiskSignal(SignalCategory.MONEY, "อ้างเป็นเจ้าหน้าที่แล้วให้โอนเงิน",
                "หน่วยงานจริงไม่โทรมาให้โอนเงิน ไม่ว่าจะเรียกว่าค่าปรับ ภาษี หรือค่าตรวจสอบ", 20)
        }
        if ("asset_probe" in hitIds && (claimsOfficial || "threat_legal" in hitIds)) {
            signals += RiskSignal(SignalCategory.SENSITIVE_INFO, "อ้างเป็นเจ้าหน้าที่แล้วถามยอดเงิน",
                "นี่คือขั้นตอนก่อนหลอกให้โอนเงินของแก๊งคอลเซ็นเตอร์ ให้วางสายแล้วโทร 1441", 20)
        }
        if ("identity_misuse" in hitIds && hitIds.any { it in setOf("authority", "call_transfer", "threat_legal") }) {
            signals += RiskSignal(SignalCategory.THREAT, "ขู่ว่าพัวพันคดี แล้วอ้างตำรวจหรือการให้ปากคำ",
                "บทพูดเดียวกับแก๊งคอลเซ็นเตอร์ ตำรวจจริงส่งหมายเรียกเป็นหนังสือ", 15)
        }
        if ("loan" in hitIds && "money_transfer" in hitIds) {
            signals += RiskSignal(SignalCategory.MONEY, "เงินกู้ที่ต้องจ่ายเงินก่อน",
                "สินเชื่อจริงหักค่าธรรมเนียมจากยอดที่อนุมัติ ไม่ให้โอนไปก่อน", 20)
        }
        if ("welfare_bait" in hitIds && (urls.isNotEmpty() || ONLINE_CONTACT.any { ctx.compact.contains(it) })) {
            signals += RiskSignal(SignalCategory.IMPERSONATION, "อ้างสวัสดิการผู้สูงอายุแล้วให้ติดต่อทางไลน์หรือลิงก์",
                "เบี้ยยังชีพจริงลงทะเบียนที่ อบต. หรือเทศบาลเท่านั้น", 20)
        }
        val moneyRules = setOf("money_transfer", "prize_refund", "loan", "investment", "job_scam", "pay_to_withdraw", "guaranteed_profit")
        // Measured on real Thai SMS: loan, prize and job bait mostly come as one line plus a link
        // or a LINE invite, with no "click here" wording for action_link to catch.
        val bait = hits.any { it.rule.id in BAIT_RULES && it.matchedTerm !in WEAK_BAIT }
        if (bait && (urls.isNotEmpty() || ONLINE_CONTACT.any { ctx.compact.contains(it) })) {
            signals += RiskSignal(SignalCategory.MONEY, "เสนอเงินกู้ รางวัล หรืองาน แล้วให้กดลิงก์หรือแอดไลน์",
                "ข้อเสนอจริงจากธนาคารหรือบริษัทไม่ส่งลิงก์แปลก ๆ มาให้กด ให้เข้าแอปหรือโทรเบอร์ทางการเอง", 12)
        }
        // "งานพาร์ทไทม์ รายได้วันละ 3,000 บาท": a job sold by its daily pay, not by the work.
        if ("job_scam" in hitIds && DAILY_PAY.containsMatchIn(ctx.compact)) {
            signals += RiskSignal(SignalCategory.MONEY, "ชวนทำงานโดยอ้างรายได้ต่อวันสูง",
                "งานจริงไม่โฆษณาว่าได้เงินทุกวันจากการกดไลค์หรือทำภารกิจ ถ้าต้องโอนเงินก่อนเริ่มงาน คือกลโกงแน่นอน", JOB_PAY_WEIGHT)
        }
        if (hitIds.any { it in moneyRules } && ("urgency" in hitIds || "action_link" in hitIds || "secrecy" in hitIds)) {
            signals += RiskSignal(SignalCategory.MONEY, "เรื่องเงินร่วมกับการเร่งหรือให้ติดต่อช่องทางอื่น",
                "การเร่งให้จ่ายเงินหรือย้ายไปคุยในไลน์ เป็นขั้นตอนหลักของกลโกงออนไลน์", 10)
        }
        val linkOrLine = urls.isNotEmpty() || ONLINE_CONTACT.any { ctx.compact.contains(it) }
        // "ฝาก100รับ200": a deposit bonus is only ever a gambling site.
        if ("gambling" !in hitIds && DEPOSIT_BONUS.containsMatchIn(ctx.compact)) {
            KnowledgeBase.rules.first { it.id == "gambling" }.let {
                signals += RiskSignal(it.category, it.title, it.detail, it.weight, "พบข้อความว่า ฝากเงินแล้วได้เงินเพิ่ม")
            }
            hitIds += "gambling"
        }
        // "คุณได้รับ 1,000 บาท" + a link: free money that leads to a gambling or phishing site.
        if (linkOrLine && FREE_MONEY.containsMatchIn(ctx.compact.lowercase())) {
            signals += RiskSignal(SignalCategory.MONEY, FREE_MONEY_TITLE,
                "ไม่มีใครแจกเงินผ่านลิงก์ ถ้ากดเข้าไปมักให้สมัครเว็บพนันหรือกรอกข้อมูลบัญชี", FREE_MONEY_WEIGHT)
        }
        // Spelling tricks to slip past filters ("สิ้uเดือu", "แ̤ต̤ก̤"): on real Thai SMS only spam does this.
        if (!speech && TextNormalizer.hasDisguisedThai(input)) {
            signals += RiskSignal(SignalCategory.DISGUISE, DISGUISE_TITLE,
                "เช่น ใช้ตัวอังกฤษแทนตัวไทย หรือใส่ขีดใต้ตัวอักษร ข้อความจริงจากธนาคารหรือร้านค้าไม่ทำแบบนี้", DISGUISE_WEIGHT)
        }
        // "กด *168# สมัคร… 3บ/ขค": a subscription that takes money from the phone bill every day.
        // Operators' own *codes (balance, packages) carry no per-message price.
        if (type == CheckType.MESSAGE && isPremiumSubscription(ctx.normalized)) {
            signals += RiskSignal(SignalCategory.ACTION, PREMIUM_TITLE,
                "กดแล้วจะถูกหักค่าโทรศัพท์ทุกวัน ส่วนรางวัลที่อ้างมักไม่ได้จริง", PREMIUM_WEIGHT)
            if (scamType == null) scamType = PREMIUM_TITLE
        }
        if (scamType == null) scamType = hits.maxByOrNull { it.rule.weight }?.takeIf { it.rule.weight >= 20 }?.rule?.title

        // 3) Learned model, messages only (it was trained on SMS, not on call transcripts).
        //    Rules OR model: measured on real Thai SMS, the two miss different scams.
        var floor = 0
        var cap = 100
        if (type == CheckType.MESSAGE && !speech) {
            val p = runCatching { messageModel()?.scamProbability(input) }.getOrNull()
            if (p != null && p < AI_SMS_VETO && !block) {
                // The model is all but sure this is an ordinary message (a bank notice, an OTP, an
                // operator's bill): weak rule signals alone do not make it a warning. A dangerous
                // score from the rules still stands.
                cap = SUSPICIOUS_THRESHOLD - 1
                signals += RiskSignal(SignalCategory.INFO, AI_GENUINE_TITLE,
                    "จุดที่พบด้านล่างยังไม่พอจะเตือน แต่ถ้ามีคนขอเงิน รหัส หรือให้กดลิงก์ ให้ตรวจสอบกับหน่วยงานโดยตรงก่อน", 0)
            }
            if (p != null && p >= AI_THRESHOLD) {
                val sure = if (p >= AI_SURE) "สูง" else "ปานกลาง"
                val rulesQuiet = signals.sumOf { it.weight } < SUSPICIOUS_THRESHOLD
                signals += RiskSignal(SignalCategory.SIMILAR_SCAM, AI_TITLE,
                    "ความมั่นใจ$sure" + (if (rulesQuiet) " แม้ไม่พบคำอันตรายชัดเจน" else "") + " อย่าเพิ่งกดลิงก์หรือโอนเงิน",
                    if (p >= AI_STRONG) AI_STRONG_WEIGHT else AI_WEIGHT)
                floor = SUSPICIOUS_THRESHOLD
            }
        }

        // The call head (model v2): trained on call transcripts, where the SMS head misses most
        // scripts. It can only raise a call to "suspicious" (a gentle caution); a warning or a
        // hang-up still needs the rules.
        var callP: Float? = null
        if (type == CheckType.MESSAGE && speech && conversation) {
            val p = runCatching { messageModel()?.callScamProbability(input) }.getOrNull()
            callP = p
            if (p != null && p >= CALL_AI_THRESHOLD) {
                signals += RiskSignal(SignalCategory.SIMILAR_SCAM, CALL_AI_TITLE,
                    "บทสนทนาคล้ายสคริปต์ของแก๊งคอลเซ็นเตอร์ ยังไม่ต้องทำตามที่ขอ ถ้าไม่แน่ใจให้วางสายแล้วโทรกลับเบอร์ทางการเอง",
                    AI_WEIGHT)
                floor = SUSPICIOUS_THRESHOLD
            }
        }

        return buildResult(type, input, signals, block, scamType, urls.map { it.raw }, phones.map { it.display }, started, floor, callP, cap)
    }

    /** A *code with a price per message ("3บ/ขค", "3บ/sms", "9บ/วัน" without a data package). */
    private fun isPremiumSubscription(normalized: String): Boolean {
        if (!PREMIUM_CODE.containsMatchIn(normalized)) return false
        // "ลุ้น" (a draw) is never part of an operator's own package offer.
        val dataPackage = DATA_PACKAGE.any { normalized.contains(it) } && !normalized.contains("ลุ้น")
        return PREMIUM_PRICE.findAll(normalized).any { it.groupValues[1] != "วัน" || !dataPackage }
    }

    /**
     * A code being sent to you (bank / app OTP SMS), not someone asking for one. Real OTP SMS
     * say "your code is 123456 (Ref: AB12)" and/or "do not tell anyone", carry no link, and
     * never ask you to pass the code on ("ห้ามแจ้งรหัส" is a warning, "แจ้งรหัสให้" a request).
     * Measured on real SMS: the narrower version let 62% of genuine OTP messages through as
     * "suspicious".
     */
    private fun isGenuineOtpNotice(ctx: TextContext): Boolean {
        val mentionsCode = "otp" in ctx.latinTokens || ctx.compact.contains("รหัส")
        if (!mentionsCode) return false
        val lower = ctx.compact.lowercase()
        if (KnowledgeBase.otpRequestPhrases.any { unNegated(lower, it) }) return false
        val tellsNotToShare = KnowledgeBase.otpNoticePhrases.any {
            lower.contains(it) || (ctx.speech && ctx.soundKey.contains(TextNormalizer.thaiSoundKey(it)))
        }
        // "…รหัสผ่านสำหรับเปิดดูเอกสารนี้คือ 18484159": the code itself follows "คือ".
        val delivers = KnowledgeBase.otpDeliveryPhrases.any { lower.contains(it) } || CODE_IS.containsMatchIn(lower)
        val hasCode = ctx.latinTokens.any { t -> t.length in 4..8 && t.all { it.isDigit() } }
        val urls = UrlAnalyzer.extract(ctx.original)
        if (urls.isNotEmpty()) {
            // "795807 คือรหัสยืนยันของคุณสำหรับ yuedpao.com", or a receipt's PDF password next to
            // the operator's own link: the code is given to you, and the link goes nowhere to type it.
            val harmless = urls.all { u -> UrlAnalyzer.isOfficial(u.host) || u.path.trim('/').isEmpty() }
            return !ctx.speech && harmless && hasCode && delivers
        }
        if (ctx.speech) return hasCode && (tellsNotToShare || delivers)
        // A text with a code, no link, no number to call and no "pass it on": a code sent to you.
        val callsSomeone = PhoneAnalyzer.extract(ctx.original).isNotEmpty()
        return (hasCode && !callsSomeone) || tellsNotToShare
    }

    private enum class Notice { WARNING, DEPOSIT }

    /**
     * Agency warnings ("ธปท. เตือนภัย: ธนาคารไม่มีนโยบายส่ง SMS แนบลิงก์…") and notices that
     * money has been paid in ("โอนเงินเบี้ยยังชีพเข้าบัญชีธนาคารของท่านเรียบร้อยแล้ว") use the same
     * words as scams, but give no link, no number to call back and no LINE to add. With any of
     * those, or with a request to pay or hand over a code, the message is scored as usual.
     */
    private fun officialNotice(ctx: TextContext, ruleIds: Set<String>): Notice? {
        if (UrlAnalyzer.extract(ctx.original).isNotEmpty()) return null
        if (PhoneAnalyzer.extract(ctx.original, minDigits = 9).isNotEmpty()) return null
        val lower = ctx.compact.lowercase()
        if (CONTACT_ID.containsMatchIn(ctx.normalized) || NOTICE_CONTACT.any { lower.contains(it) }) return null
        // An account number to pay into ("กรุงไทย 890-432-9022") is a channel too.
        if (LONG_NUMBER.containsMatchIn(ctx.original)) return null
        // A warning names the very tricks it warns about (links, apps, "บัญชีปลอดภัย").
        if (WARNING_MARKERS.any { lower.contains(it) }) return Notice.WARNING
        if (ruleIds.any { it in NOTICE_BREAKERS }) return null
        if (DEPOSIT_TO_YOU.containsMatchIn(lower) && NOTICE_PAYMENT.none { lower.contains(it) }) return Notice.DEPOSIT
        return null
    }

    /** [term] occurs in [text] at least once without "ห้าม / อย่า / ไม่" right before it. */
    private fun unNegated(text: String, term: String): Boolean {
        var i = text.indexOf(term)
        while (i >= 0) {
            val before = text.substring(maxOf(0, i - 6), i)
            if (NEGATIONS.none { before.endsWith(it) }) return true
            i = text.indexOf(term, i + 1)
        }
        return false
    }

    // ------------------------------------------------------------------ phones

    private fun analyzePhones(input: String, phones: List<PhoneAnalyzer.ParsedPhone>, rules: UserRules, started: Long): RiskResult {
        val signals = mutableListOf<RiskSignal>()
        var block = false
        for (p in phones.take(3)) {
            val a = PhoneAnalyzer.analyze(p, rules.blockedNumbers, fromMessage = false)
            signals += a.signals
            block = block || a.block
        }
        return buildResult(CheckType.PHONE, input, signals, block, null, emptyList(), phones.map { it.display }, started)
    }

    // ------------------------------------------------------------------ transactions

    fun analyzeTransaction(input: TransactionInput, rules: UserRules = UserRules()): RiskResult {
        val started = System.nanoTime()
        val signals = mutableListOf<RiskSignal>()
        var block = false
        for (s in input.situations) {
            signals += RiskSignal(SignalCategory.TRANSACTION, s.label, adviceFor(s), s.weight)
            block = block || s.block
        }
        if (!input.knowsRecipientPersonally) {
            signals += RiskSignal(SignalCategory.TRANSACTION, "ไม่รู้จักผู้รับเงินเป็นการส่วนตัว",
                "เงินที่โอนให้คนแปลกหน้า มักตามคืนไม่ได้", 15)
        }
        val amount = input.amount
        if (amount != null && amount >= 50_000) {
            signals += RiskSignal(SignalCategory.TRANSACTION, "จำนวนเงินสูงมาก",
                "ยอด ${formatBaht(amount)} บาท ควรปรึกษาลูกหลานหรือธนาคารก่อนโอนทุกครั้ง", 15)
        } else if (amount != null && amount >= 10_000) {
            signals += RiskSignal(SignalCategory.TRANSACTION, "จำนวนเงินค่อนข้างสูง",
                "ยอด ${formatBaht(amount)} บาท ควรตรวจสอบให้แน่ใจก่อนโอน", 8)
        }
        val note = TextNormalizer.sanitizeInput(input.note)
        var scamType: String? = null
        if (note.isNotBlank()) {
            val noteResult = analyzeText(CheckType.MESSAGE, note, rules, started)
            signals += noteResult.signals.filter { it.weight != 0 || it.category != SignalCategory.INFO }
            block = block || noteResult.shouldBlock
            scamType = noteResult.matchedScamType
        }
        if (scamType == null) scamType = input.situations.maxByOrNull { it.weight }?.takeIf { it.weight >= 30 }?.label
        return buildResult(CheckType.TRANSACTION, note, signals, block, scamType, emptyList(), emptyList(), started)
    }

    private fun adviceFor(s: TransactionSituation): String = when (s) {
        TransactionSituation.SAFE_ACCOUNT -> "ไม่มีหน่วยงานใดให้โอนเงินไปตรวจสอบ นี่คือกลโกงแน่นอน"
        TransactionSituation.AUTHORITY_CLAIM -> "เจ้าหน้าที่จริงไม่ขอให้โอนเงิน ให้วางสายแล้วโทรหาหน่วยงานนั้นเอง"
        TransactionSituation.CALL_INSTRUCTED -> "คนที่โทรมาสั่งให้โอนเงิน มักเป็นมิจฉาชีพ"
        TransactionSituation.FEE_FIRST -> "เงินกู้หรือรางวัลจริง ไม่ต้องจ่ายเงินก่อน"
        TransactionSituation.HIGH_RETURN -> "การลงทุนที่การันตีกำไรสูง มักเป็นแชร์ลูกโซ่"
        TransactionSituation.ONLINE_ONLY -> "มิจฉาชีพมักสร้างความสนิทใจทางออนไลน์ก่อนขอเงิน"
        TransactionSituation.SECRECY -> "การห้ามบอกใคร คือการตัดคุณจากคนที่จะช่วยเตือน"
        TransactionSituation.URGENT -> "ยิ่งถูกเร่ง ยิ่งต้องหยุดคิดและถามคนใกล้ตัวก่อน"
        TransactionSituation.NAME_MISMATCH -> "บริษัทจริงรับเงินผ่านบัญชีชื่อบริษัท ไม่ใช่บัญชีบุคคล"
        TransactionSituation.TOO_GOOD_DEAL -> "ของถูกเกินจริงและไม่รับเก็บเงินปลายทาง มักเป็นร้านปลอม"
        TransactionSituation.REMOTE_APP -> "แอปที่ให้ควบคุมเครื่อง ทำให้มิจฉาชีพโอนเงินออกเองได้"
    }

    // ------------------------------------------------------------------ result

    private fun buildResult(
        type: CheckType,
        input: String,
        rawSignals: List<RiskSignal>,
        block: Boolean,
        scamType: String?,
        urls: List<String>,
        phones: List<String>,
        started: Long,
        floor: Int = 0,
        callAiProbability: Float? = null,
        cap: Int = 100,
    ): RiskResult {
        // Same title twice (e.g. two links both "http") -> keep the strongest one.
        val signals = rawSignals
            .groupBy { it.title }
            .map { (_, group) -> group.maxBy { it.weight } }
            .sortedByDescending { it.weight }
            .toMutableList()

        var score = signals.sumOf { it.weight }.coerceIn(0, 100)
        if (block) score = maxOf(score, BLOCK_FLOOR)
        score = maxOf(score, floor)
        if (score < DANGEROUS_THRESHOLD) score = minOf(score, cap)
        val level = levelFor(score)

        if (signals.none { it.weight > 0 || it.category == SignalCategory.INFO }) {
            signals += RiskSignal(SignalCategory.INFO, "ไม่พบคำหรือรูปแบบที่เป็นอันตราย",
                "ตรวจคำ ลิงก์ เบอร์โทร และกลโกงที่รู้จักแล้ว", 0)
        }

        val summary = when {
            block -> "หยุดก่อน! นี่คือรูปแบบของมิจฉาชีพ อย่าทำตาม อย่าโอนเงิน และอย่าให้ข้อมูลใด ๆ"
            level == RiskLevel.DANGEROUS -> "มีหลายสัญญาณของมิจฉาชีพ อย่าทำตาม"
            level == RiskLevel.SUSPICIOUS -> "ควรตรวจสอบก่อน ถามลูกหลานหรือหน่วยงานโดยตรง"
            else -> "ไม่พบสัญญาณอันตราย แต่ถ้ามีคนขอเงินหรือรหัส ให้ระวัง"
        }

        val elapsed = (System.nanoTime() - started) / 1_000_000
        return RiskResult(
            type = type,
            score = score,
            level = level,
            shouldBlock = block,
            summary = summary,
            signals = signals,
            advice = buildAdvice(type, level, block, signals),
            matchedScamType = if (level == RiskLevel.SAFE) null else scamType,
            inputPreview = TextNormalizer.preview(input),
            extractedUrls = urls,
            extractedPhones = phones,
            analyzedAt = clock(),
            elapsedMs = elapsed,
            callAiProbability = callAiProbability,
        )
    }

    private fun buildAdvice(type: CheckType, level: RiskLevel, block: Boolean, signals: List<RiskSignal>): List<String> {
        val cats = signals.filter { it.weight > 0 }.map { it.category }.toSet()
        val advice = LinkedHashSet<String>()
        if (block || level == RiskLevel.DANGEROUS) {
            advice += "อย่าตอบกลับ อย่ากดลิงก์ และอย่าโทรกลับเบอร์ในข้อความ"
        }
        if (SignalCategory.SENSITIVE_INFO in cats) advice += "ห้ามบอกรหัส OTP รหัสผ่าน หรือเลขบัตรกับใครเด็ดขาด"
        if (SignalCategory.MONEY in cats || type == CheckType.TRANSACTION && level != RiskLevel.SAFE) {
            advice += "ยังไม่ต้องโอนเงิน ให้ปรึกษาลูกหลานหรือคนที่ไว้ใจก่อน"
        }
        if (SignalCategory.IMPERSONATION in cats || SignalCategory.THREAT in cats) {
            advice += "ถ้าอ้างเป็นหน่วยงาน ให้วางสาย แล้วโทรหาหน่วยงานนั้นจากเบอร์ทางการด้วยตัวเอง"
        }
        if (SignalCategory.REMOTE_ACCESS in cats || SignalCategory.LINK in cats && block) {
            advice += "ห้ามติดตั้งแอปหรือให้สิทธิ์ควบคุมเครื่องตามที่ถูกบอก"
        }
        if (signals.any { it.title == PREMIUM_TITLE }) {
            advice += "ไม่ต้องกดรหัสนี้ ถ้าเผลอสมัครไปแล้ว กด *137 แล้วโทรออก (ฟรี) เพื่อยกเลิกบริการเสริม"
        }
        if (type == CheckType.PHONE && level != RiskLevel.SAFE) advice += "บล็อกเบอร์นี้ และไม่ต้องรับสายอีก"
        if (level != RiskLevel.SAFE) advice += "ถ้าโอนเงินไปแล้ว รีบโทรธนาคารของคุณ และสายด่วน 1441 ทันที"
        if (level == RiskLevel.SAFE) advice += "ถ้าไม่แน่ใจ ส่งให้ลูกหลานช่วยดู หรือโทรสายด่วน 1441 ได้ตลอด 24 ชั่วโมง"
        return advice.toList()
    }

    companion object {
        private val NEGATIONS = listOf("ห้าม", "อย่า", "ไม่", "ไม่ต้อง", "ไม่ควร")
        /** The caller presents as an official body or as a step in a legal process. */
        private val OFFICIAL_CLAIM = setOf("authority", "call_transfer", "identity_misuse")
        private val SCREEN_SHARE_PARTNERS = setOf(
            "bank_brand", "money_transfer", "prize_refund", "authority", "safe_account", "credentials", "identity", "secrecy",
        )
        /** Screen sharing is normal in a work meeting; with a "staff member" or a bank account it is not. */
        private val SCREEN_SHARE_CONTEXT = listOf("เจ้าหน้าที่", "บัญชี", "ทำรายการ", "โอน", "แอปธนาคาร")
        private val APPROVE_PARTNERS = setOf(
            "prize_refund", "authority", "money_transfer", "safe_account", "urgency", "secrecy", "threat_legal",
        )
        private val APPROVE_CONTEXT = listOf("ยกเลิกรายการ", "เจ้าหน้าที่", "คืนเงิน", "เงินคืน")
        private val ONLINE_CONTACT = listOf("ไลน์", "ลิงก์", "เพิ่มเพื่อน", "line")
        private val BAIT_RULES = setOf("loan", "prize_refund", "job_scam", "investment", "gambling")
        /** "รายได้วันละ 3,000 บาท", "วันละ3000", "2,000บาท/วัน", "500บาทต่อวัน" (compact text). */
        private val DAILY_PAY = Regex("(?:วันละ|รายวัน|ทุกวัน)\\d{3,}|\\d{3,}(?:(?:บาท|บ)(?:ต่อ)?วัน|ต่อวัน)")
        private val CODE_IS = Regex("คือ\\d{4,8}(?!\\d)")
        private val LONG_NUMBER = Regex("\\d(?:[\\d\\- ]{7,})\\d")
        private const val JOB_PAY_WEIGHT = 15
        private val DELIVERY_ETA = Regex("(?:น(?:ำ|ํา)ส่ง|น(?:ำ|ํา)จ่าย|จัดส่ง|ส่งถึง)[ก-๙a-z0-9]{0,20}ภายในวันนี้")
        private val WARNING_MARKERS = listOf("เตือนภัย", "ไม่มีนโยบาย", "อย่าหลงเชื่อ", "เตือนอย่า", "ขอเตือน")
        /** Paid to you: "เข้าบัญชีธนาคารของท่าน", "เข้าบัญชีสมาชิก", "เข้าบัญชีธนาคารตามปกติ". */
        private val DEPOSIT_TO_YOU = Regex("เข้าบัญชี(?:ธนาคาร)?(?:ของท่าน|ของคุณ|สมาชิก|ตามปกติ|ผู้มีสิทธิ)")
        private val NOTICE_PAYMENT = listOf("โอนคืน", "โอนกลับ", "ค่าธรรมเนียม", "ชำระ", "ค่าดำเนินการ", "ค่าภาษี", "ปลดล็อก", "ถอนเงิน", "ยืนยันตัวตน")
            .map { TextNormalizer.compact(TextNormalizer.normalize(it)) } // "ดำ" is stored as "ดํา"
        private val NOTICE_CONTACT = listOf("แอด", "เพิ่มเพื่อน", "ไอดีไลน์", "idline", "lineid", "ติดต่อกลับ", "โทรกลับ", "ติดต่อเจ้าหน้าที่")
        private val CONTACT_ID = Regex("@[a-z0-9_.]{3,}|(?:line|ไลน์)\\s*(?:id)?\\s*[:：]")
        /** Anything that asks for a code or money, threatens, or pushes an app is never a plain notice. */
        private val NOTICE_BREAKERS = setOf(
            "credentials", "pay_to_withdraw", "threat_legal", "safe_account", "install_app", "remote_access", "secrecy",
            "loan", "job_scam", "gambling", "screen_share", "approve_in_bank_app", "identity_misuse", "call_transfer",
        )
        /** In a pay-in notice: the account and the agency are the subject, not a request. */
        private val DEPOSIT_MUTED = setOf("identity", "money_transfer", "authority", "investment", "welfare_bait", "prize_refund")
        /** Words that telco cashback and loan bills use every day. */
        private val WEAK_BAIT = setOf("เงินคืน", "คืนเงิน", "สินเชื่อ", "เงินกู้")

        const val DISGUISE_TITLE = "สะกดแปลก ๆ เพื่อหลบระบบกรอง"
        const val DISGUISE_WEIGHT = 25
        const val PREMIUM_TITLE = "ชวนกดรหัสสมัครบริการที่หักเงินรายวัน"
        const val PREMIUM_WEIGHT = 30
        // "*168#", "*480*641#", and without the star: "กด5909#".
        // Compact text (no spaces): "ฝาก100รับ200", "ฝาก 50 บาท รับ 150".
        private val DEPOSIT_BONUS = Regex("ฝาก\\d+(?:บาท|บ)?รับ\\d+")
        // "ได้รับ 6,000 THB", "รับ 240 บาทฟรี", "ได้รับหนึ่งพัน", "ได้รับสิทธิ์K-BANK 100,000 บาท", "รับโควต้า130,000บาท".
        private val FREE_MONEY = Regex("(?:ได้รับ|รับ)(?:เงิน|สิทธิ์?|โควต้า)?[ก-๙a-z]{0,8}?(?:\\d{3,}(?:บาท|thb)|หนึ่งพัน|\\d+บาทฟรี)")
        const val FREE_MONEY_TITLE = "บอกว่าคุณได้เงิน แล้วให้กดลิงก์"
        private const val FREE_MONEY_WEIGHT = 22
        private val PREMIUM_CODE = Regex("\\*\\d{2,4}(?:\\*\\d{1,4})*#|กด\\s*\\d{3,5}#")
        private val PREMIUM_PRICE = Regex("\\d+\\s*(?:บาท|บ)\\.?\\s*[/.]?\\s*(ขค|sms|ข้อความ|วัน)")
        private val DATA_PACKAGE = listOf("เน็ต", "gb", "mb", "โทรฟรี", "นาที")
        const val SUSPICIOUS_THRESHOLD = 30
        const val DANGEROUS_THRESHOLD = 60
        const val BLOCK_FLOOR = 85
        /**
         * Model probability that counts as "looks like a scam". The int8 model scores a little
         * lower than the original; 0.30 was chosen on the dev half of the real-SMS set to give
         * the original's catch rate and false-alarm rate at 0.5 (docs/evaluation/REAL_SMS.md).
         */
        const val AI_THRESHOLD = 0.30f
        const val AI_SURE = 0.90f
        const val AI_WEIGHT = 10
        /**
         * A very sure model counts like a strong rule, so one more warning sign (a short link, a
         * gambling word) makes the message dangerous. Chosen on the dev half of the real-SMS set
         * with model v5: scam SMS rated dangerous 110 -> 133 of 224, normal and OTP SMS unchanged.
         */
        const val AI_STRONG = 0.95f
        const val AI_STRONG_WEIGHT = 30
        /**
         * Below this the model is all but sure a message is ordinary, and a rule score short of
         * "dangerous" is not shown as a warning. Chosen on the dev half of the real-SMS set with
         * model v7 (see docs/evaluation/REAL_SMS.md).
         */
        const val AI_SMS_VETO = 0.003f
        const val AI_GENUINE_TITLE = "AI มั่นใจว่าเป็นข้อความทั่วไป"
        const val AI_TITLE = "AI ประเมินว่าคล้าย SMS หลอกลวง"
        const val CALL_AI_TITLE = "AI ประเมินว่าบทสนทนาคล้ายมิจฉาชีพ"
        /** Chosen on the development calls; see docs/LIVE_CALL.md. */
        const val CALL_AI_THRESHOLD = 0.90f
        const val SIM_HIGH = 0.45
        const val SIM_MEDIUM = 0.32
        const val SIM_LOW = 0.22

        fun levelFor(score: Int): RiskLevel = when {
            score >= DANGEROUS_THRESHOLD -> RiskLevel.DANGEROUS
            score >= SUSPICIOUS_THRESHOLD -> RiskLevel.SUSPICIOUS
            else -> RiskLevel.SAFE
        }

        fun formatBaht(amount: Double): String = String.format(java.util.Locale.US, "%,.0f", amount)
    }
}

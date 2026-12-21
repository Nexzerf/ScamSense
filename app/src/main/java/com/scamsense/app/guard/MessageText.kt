package com.scamsense.app.guard

/**
 * Which notifications are messages, and what text to check. Pure, for tests.
 */
object MessageText {

    /** Chat / SMS / mail apps whose notifications carry message text. */
    private val APPS = mapOf(
        "com.google.android.apps.messaging" to "ข้อความ",
        "com.samsung.android.messaging" to "ข้อความ",
        "com.android.mms" to "ข้อความ",
        "com.oneplus.mms" to "ข้อความ",
        "com.coloros.mms" to "ข้อความ",
        "com.miui.mms" to "ข้อความ",
        "com.huawei.message" to "ข้อความ",
        "jp.naver.line.android" to "LINE",
        "com.facebook.orca" to "Messenger",
        "com.facebook.mlite" to "Messenger",
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp",
        "org.telegram.messenger" to "Telegram",
        "org.telegram.messenger.web" to "Telegram",
        "org.thunderdog.challegram" to "Telegram",
        "com.facebook.katana" to "Facebook",
        "com.facebook.lite" to "Facebook",
        "com.instagram.android" to "Instagram",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.viber.voip" to "Viber",
        "com.tencent.mm" to "WeChat",
        "org.thoughtcrime.securesms" to "Signal",
        "com.discord" to "Discord",
        "com.kakao.talk" to "KakaoTalk",
        "com.google.android.gm" to "Gmail",
    )

    /**
     * Chat apps whose screens are read while open ([ChatScreenService]). Not SMS and mail (their
     * notifications carry the whole message), nor Facebook, Instagram and TikTok, whose screens are
     * mostly feeds: their messages are checked from notifications.
     */
    val CHAT_APPS: Set<String> = APPS.filterValues { it !in setOf("ข้อความ", "Gmail", "Facebook", "Instagram", "TikTok") }.keys

    /** App name to show ("LINE"), or null when [pkg] is not a messaging app. */
    fun appName(pkg: String, defaultSmsPackage: String?): String? =
        APPS[pkg] ?: if (pkg == defaultSmsPackage) "ข้อความ" else null

    /** Placeholders chat apps show instead of real text. */
    private val NOT_TEXT = listOf("รูปภาพ", "สติกเกอร์", "sticker", "photo", "image", "ส่งรูป", "ข้อความใหม่", "new message", "messages", "ข้อความ")

    /**
     * The newest message in the notification: the last MessagingStyle message, else the
     * big text, else the text. Null when there is nothing worth checking.
     */
    fun pick(text: CharSequence?, bigText: CharSequence?, messages: List<CharSequence>): String? {
        val raw = messages.lastOrNull { !it.isNullOrBlank() } ?: bigText?.takeIf { it.isNotBlank() } ?: text ?: return null
        val s = raw.toString().trim()
        if (s.length < MIN_LENGTH) return null
        if (NOT_TEXT.any { s.equals(it, ignoreCase = true) }) return null
        if (Regex("^\\d+ (ข้อความใหม่|new messages?)$", RegexOption.IGNORE_CASE).matches(s)) return null
        return s.take(MAX_LENGTH)
    }

    /** Same text from the same app in [windowMs] counts once (apps re-post and update notifications). */
    class Dedupe(private val windowMs: Long = 10 * 60_000L) {
        private val seen = LinkedHashMap<String, Long>()

        @Synchronized
        fun firstTime(pkg: String, text: String, now: Long): Boolean {
            seen.entries.removeAll { now - it.value > windowMs }
            val key = pkg + '\u0000' + text
            if (key in seen) return false
            seen[key] = now
            while (seen.size > 200) seen.remove(seen.keys.first())
            return true
        }
    }

    const val MIN_LENGTH = 12
    const val MAX_LENGTH = 2_000
}

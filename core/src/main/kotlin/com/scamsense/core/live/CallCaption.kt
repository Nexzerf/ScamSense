package com.scamsense.core.live

import com.scamsense.core.engine.TextNormalizer

/**
 * What the in-call caption shows: the last few lines the speech recogniser heard from the
 * other side, the sentence still being spoken, and the risky words in them (so the user can
 * see why OnTumMai is worried). It lives in memory for one call only and is never saved.
 */
class CallCaption(private val keepLines: Int = 2, private val maxChars: Int = 140) {

    private val lines = ArrayDeque<String>()

    /** Finished lines, oldest first (at most [keepLines]). */
    val shown: List<String> get() = lines.toList()

    /** The sentence still being spoken ("" when there is none). */
    var partial: String = ""
        private set

    val isEmpty: Boolean get() = lines.isEmpty() && partial.isEmpty()

    /** A finished line replaces the look at the sentence while it was still being spoken. */
    fun onLine(raw: String) {
        val t = tidy(raw) ?: return
        lines.addLast(t)
        while (lines.size > keepLines) lines.removeFirst()
        partial = ""
    }

    fun onPartial(raw: String) {
        partial = tidy(raw).orEmpty()
    }

    /**
     * Drops recogniser noise the same way the monitor does, masks long digit runs (account,
     * ID card and phone numbers) and keeps the end of a very long line.
     */
    private fun tidy(raw: String): String? {
        val t = LiveCallMonitor.clean(raw) ?: return null
        val masked = TextNormalizer.maskSensitiveDigits(t)
        return if (masked.length <= maxChars) masked else "…" + masked.takeLast(maxChars).trimStart()
    }

    companion object {
        /**
         * Words that scam scripts lean on. Only for highlighting what the caller said: they do
         * not change any decision (the analyzer does that).
         */
        val RISKY_WORDS: List<String> = listOf(
            "โอน", "บัญชี", "รหัส", "otp", "โอทีพี", "ลิงก์", "ลิงค์", "ลิ้งค์", "แอป", "แอพ",
            "ติดตั้ง", "ตำรวจ", "ฟอกเงิน", "คดี", "หมายจับ", "อายัด", "ปปง", "ดีเอสไอ", "dsi",
            "พัสดุ", "ศุลกากร", "ยืนยันตัวตน", "เลขบัตร", "บัตรประชาชน", "ไลน์", "anydesk",
            "teamviewer", "สแกน", "ห้ามวางสาย", "ห้ามบอก", "ค่าธรรมเนียม", "มัดจำ", "ปลอดภัย",
        )

        /** Where the risky words are in [text], merged where they touch or overlap. */
        fun riskyRanges(text: String): List<IntRange> {
            val lower = text.lowercase()
            val found = ArrayList<IntRange>()
            for (w in RISKY_WORDS) {
                var i = lower.indexOf(w)
                while (i >= 0) {
                    found += i until i + w.length
                    i = lower.indexOf(w, i + w.length)
                }
            }
            if (found.isEmpty()) return found
            found.sortBy { it.first }
            val merged = ArrayList<IntRange>()
            var cur = found[0]
            for (r in found.drop(1)) {
                cur = if (r.first <= cur.last + 1) cur.first..maxOf(cur.last, r.last) else { merged += cur; r }
            }
            merged += cur
            return merged
        }
    }
}

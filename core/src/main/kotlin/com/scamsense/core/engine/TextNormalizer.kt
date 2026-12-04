package com.scamsense.core.engine

import java.text.Normalizer

/**
 * Normalizes Thai/English text so that keyword and similarity matching is robust to
 * the tricks scammers use to dodge filters: zero-width characters, Thai digits,
 * full-width letters, look-alike Cyrillic/Greek letters, and punctuation/spaces
 * inserted between letters (e.g. "บ.ช.ธนาคาร", "O T P").
 *
 * All functions are pure and linear-time (no backtracking regex), so they are safe
 * against ReDoS even for hostile input.
 */
object TextNormalizer {

    /** Hard cap on analysed input; protects memory/CPU from oversized shared text. */
    const val MAX_INPUT_CHARS = 5_000

    private val HOMOGLYPHS: Map<Char, Char> = mapOf(
        // Cyrillic
        'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'х' to 'x',
        'у' to 'y', 'і' to 'i', 'ј' to 'j', 'ѕ' to 's', 'ԁ' to 'd', 'ӏ' to 'l',
        'к' to 'k', 'м' to 'm', 'н' to 'h', 'т' to 't', 'в' to 'b',
        // Greek
        'ο' to 'o', 'α' to 'a', 'ν' to 'v', 'κ' to 'k', 'τ' to 't', 'ι' to 'i',
        'ρ' to 'p', 'ε' to 'e',
    )

    /**
     * Cleans untrusted input (from the keyboard, clipboard, speech or other apps):
     * removes control characters except newlines/tabs and caps the length.
     */
    fun sanitizeInput(raw: CharSequence?): String {
        if (raw == null) return ""
        val limit = minOf(raw.length, MAX_INPUT_CHARS)
        val sb = StringBuilder(limit)
        for (i in 0 until limit) {
            val c = raw[i]
            if (c == '\n' || c == '\t' || !Character.isISOControl(c)) sb.append(c)
        }
        return sb.toString().trim()
    }

    fun isThai(c: Char): Boolean = c in 'ก'..'๛'

    private fun isZeroWidth(c: Char): Boolean =
        c.code in 0x200B..0x200F || c.code == 0x2060 || c.code == 0xFEFF || c.code == 0x00AD

    /** Lower-cased, NFKC-normalized text with look-alikes folded and whitespace collapsed. */
    fun normalize(text: String): String {
        // Marks stacked under letters ("แ̤ต̤ก̤", "พาร̲ว̲ย̲") are dropped before NFKC can fuse them.
        val nfkc = Normalizer.normalize(stripDiacritics(text), Normalizer.Form.NFKC)
        val sb = StringBuilder(nfkc.length)
        var lastWasSpace = false
        for (raw in nfkc) {
            if (isZeroWidth(raw)) continue
            var c = raw
            if (c in '๐'..'๙') c = '0' + (c - '๐') // Thai digits -> ASCII
            c = HOMOGLYPHS[c] ?: c.lowercaseChar()
            c = HOMOGLYPHS[c] ?: c
            if (c.isWhitespace()) {
                if (!lastWasSpace && sb.isNotEmpty()) sb.append(' ')
                lastWasSpace = true
            } else {
                sb.append(c)
                lastWasSpace = false
            }
        }
        // "เเ" (two sara e) is a common way to fake "แ" and dodge filters.
        var out = thaiOrder(unmaskLatin(sb.toString().trim())).replace("เเ", "แ")
        for ((from, to) in SPELLING) out = out.replace(from, to)
        return out
    }

    /** Common misspellings of words the rules look for ("คลิ๊ก", "ลิงค์"), longest first. */
    private val SPELLING = listOf(
        "ลิ้งค์" to "ลิงก์", "ลิ๊งค์" to "ลิงก์", "ลิงค์" to "ลิงก์",
        "คลิ๊ก" to "คลิก", "คลิ้ก" to "คลิก", "คลิ๊ค" to "คลิก", "คลิค" to "คลิก",
    )

    private fun isDiacritic(c: Char) = c.code in 0x0300..0x036F

    private fun stripDiacritics(text: String): String =
        if (text.none(::isDiacritic)) text else text.filterNot(::isDiacritic)

    /** Latin letters spammers put inside Thai words because they look alike ("สิ้uเดือu"). */
    private val LATIN_LOOKALIKE = mapOf('u' to 'น', 'o' to 'อ', 's' to 'ร')

    private fun isBreak(c: Char) = c.isWhitespace() || c in ".,!/:;)("

    /**
     * Turns look-alike Latin letters inside Thai back into Thai: a single letter right after a Thai
     * character ("ทุu", "ซื้oฟsี") and "ll" before Thai ("llจก" = แจก). Longer Latin words
     * ("sms", "MV") are left alone. Linear time.
     */
    private fun unmaskLatin(s: String): String {
        if (s.none { it in 'a'..'z' }) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c !in 'a'..'z') { out.append(c); i++; continue }
            var j = i
            while (j < s.length && s[j] in 'a'..'z') j++
            val prevThai = i > 0 && isThai(s[i - 1])
            val nextThai = j < s.length && isThai(s[j])
            val nextEnd = j == s.length || isBreak(s[j])
            val mapped = LATIN_LOOKALIKE[c]
            when {
                j - i == 2 && c == 'l' && s[i + 1] == 'l' && nextThai -> out.append('แ')
                j - i == 1 && mapped != null && prevThai && (nextThai || nextEnd) -> out.append(mapped)
                else -> out.append(s, i, j)
            }
            i = j
        }
        return out.toString()
    }

    private fun isTone(c: Char) = c in '\u0E48'..'\u0E4B'

    /**
     * One spelling for the same Thai: "ๅ" (lakkhangyao, used as a fake "า") becomes "า", and
     * nikhahit typed before the tone mark ("ถํ้า") is put after it, as NFKC writes "ถ้ำ".
     */
    private fun thaiOrder(s: String): String {
        if (s.none { it == '\u0E45' || it == '\u0E4D' }) return s
        val a = s.replace('\u0E45', '\u0E32').toCharArray()
        for (k in 0 until a.size - 1) {
            if (a[k] == '\u0E4D' && isTone(a[k + 1])) { a[k] = a[k + 1]; a[k + 1] = '\u0E4D' }
        }
        return String(a)
    }

    /**
     * Tricks used to hide words from filters: marks stacked under Thai letters, look-alike
     * Latin letters inside Thai words, "ll" for "แ", "ๅ" for "า". Measured on real Thai SMS:
     * found in gambling spam, never in ordinary or OTP messages.
     */
    fun hasDisguisedThai(original: String): Boolean {
        val s = original
        for (i in s.indices) {
            val c = s[i]
            if (isDiacritic(c) && i > 0 && (isThai(s[i - 1]) || isDiacritic(s[i - 1]))) return true
            if (c == '\u0E45' && (i == 0 || s[i - 1] !in "ฤฦ")) return true
            if (c.isLetter() && c.code < 0x80) {
                var j = i
                while (j < s.length && s[j].isLetter() && s[j].code < 0x80) j++
                val run = j - i
                val prevThai = i > 0 && isThai(s[i - 1])
                val nextThai = j < s.length && isThai(s[j])
                if (i == 0 || !(s[i - 1].isLetter() && s[i - 1].code < 0x80)) {
                    if (run == 1 && prevThai && (nextThai || j == s.length || isBreak(s[j]))) return true
                    if (run == 2 && s[i].lowercaseChar() == 'l' && s[i + 1].lowercaseChar() == 'l' && nextThai) return true
                }
            }
        }
        return false
    }

    /**
     * Keeps only Thai letters, ASCII letters and digits. Used for substring matching
     * so that "บ.ช. ธนาคาร" and "O-T-P" still match "บชธนาคาร" and "otp".
     */
    fun compact(normalized: String): String {
        val sb = StringBuilder(normalized.length)
        for (c in normalized) {
            if (isThai(c) || c in 'a'..'z' || c in '0'..'9') sb.append(c)
        }
        return sb.toString()
    }

    /**
     * Latin words and digit runs, split separately ("รหัสotp123" -> otp, 123).
     * Runs of single letters ("O T P", "o.t.p") are also joined into one token so
     * spacing tricks cannot hide short keywords.
     */
    fun latinTokens(normalized: String): Set<String> {
        val out = HashSet<String>()
        val sb = StringBuilder()
        val singles = StringBuilder()
        var mode = 0 // 0 none, 1 letters, 2 digits
        fun flushSingles() {
            if (singles.length >= 2) out.add(singles.toString())
            singles.setLength(0)
        }
        fun flush() {
            if (sb.isNotEmpty()) {
                val tok = sb.toString()
                out.add(tok)
                if (mode == 1 && tok.length == 1) singles.append(tok) else flushSingles()
            }
            sb.setLength(0)
        }
        for (c in normalized) {
            val m = when (c) {
                in 'a'..'z' -> 1
                in '0'..'9' -> 2
                else -> 0
            }
            if (m != mode) flush()
            // Thai letters or line breaks end a run of spaced single letters.
            if (m == 0 && (isThai(c) || c == '\n')) flushSingles()
            if (m != 0) sb.append(c)
            mode = m
        }
        flush()
        flushSingles()
        return out
    }

    /**
     * Masks long digit runs (account numbers, ID cards, phone numbers) for storage and
     * sharing, keeping the last 3 digits so the user can still recognise them.
     */
    fun maskSensitiveDigits(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text[i].isDigit()) {
                var j = i
                var digits = 0
                while (j < text.length && (text[j].isDigit() || text[j] == '-' || text[j] == ' ')) {
                    if (text[j].isDigit()) digits++
                    j++
                }
                // Trim trailing separators back out of the run.
                while (j > i && !text[j - 1].isDigit()) j--
                val run = text.substring(i, j)
                if (digits >= 6) {
                    var keep = 3
                    val masked = StringBuilder(run.length)
                    for (k in run.indices.reversed()) {
                        val ch = run[k]
                        if (ch.isDigit()) {
                            masked.append(if (keep > 0) ch else '•')
                            keep--
                        } else {
                            masked.append(ch)
                        }
                    }
                    sb.append(masked.reverse())
                } else {
                    sb.append(run)
                }
                i = j
            } else {
                sb.append(text[i])
                i++
            }
        }
        return sb.toString()
    }

    /**
     * Sound-alike key for Thai, used only for speech transcripts: speech recognition often
     * picks the wrong letter of a same-sounding group (ศ/ษ/ส, ธ/ท, ณ/น, ร/ล …) or drops
     * tone marks. Collapsing those makes "บันชีปลอดพัย" match "บัญชีปลอดภัย".
     */
    fun thaiSoundKey(compact: String): String {
        val sb = StringBuilder(compact.length)
        for (c in compact) {
            when (c) {
                '\u0E48', '\u0E49', '\u0E4A', '\u0E4B', '\u0E4C', '\u0E47' -> Unit // tone marks, thanthakhat, maitaikhu
                'ศ', 'ษ', 'ซ' -> sb.append('ส')
                'ฎ' -> sb.append('ด')
                'ฏ' -> sb.append('ต')
                'ฐ', 'ฑ', 'ฒ', 'ธ', 'ถ' -> sb.append('ท')
                'ณ' -> sb.append('น')
                'ญ' -> sb.append('ย')
                'ภ', 'ผ' -> sb.append('พ')
                'ฝ' -> sb.append('ฟ')
                'ข', 'ฃ', 'ฅ', 'ฆ' -> sb.append('ค')
                'ฉ', 'ฌ' -> sb.append('ช')
                'ร', 'ฬ' -> sb.append('ล')
                'ใ' -> sb.append('ไ')
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /**
     * Speech transcripts only: the recogniser writes spoken acronyms and English loanwords as
     * Thai syllables ("ปอปองอ" for ปปง., "ดีเอสลาย" for DSI, "แอดลาย" for add LINE). Rewrites them
     * to the written form the keyword rules use. Applied to [compact] text (no spaces).
     */
    fun speechFixes(compact: String): String {
        if (SPOKEN_FORMS.none { compact.contains(it.first) }) return compact
        // One left-to-right pass, so a rewritten word is never rewritten again ("แอดไล" inside "แอดไลน์").
        val sb = StringBuilder(compact.length + 8)
        var i = 0
        outer@ while (i < compact.length) {
            for ((spoken, written) in SPOKEN_FORMS) {
                if (compact.startsWith(written, i)) { sb.append(written); i += written.length; continue@outer }
                if (compact.startsWith(spoken, i)) { sb.append(written); i += spoken.length; continue@outer }
            }
            sb.append(compact[i++])
        }
        return sb.toString()
    }

    /** Longest first, so a longer spelling is rewritten before a shorter one inside it. */
    private val SPOKEN_FORMS: List<Pair<String, String>> = listOf(
        "ปอปองอ" to "ปปง", "ปอปอโง" to "ปปง", "ปอปอสอ" to "ปปส",
        "ดีเอสลาย" to "ดีเอสไอ", "ดีเอสอาย" to "ดีเอสไอ", "ดีเอสไอย" to "ดีเอสไอ",
        "ทอปอทอ" to "ธปท", "ธอปอทอ" to "ธปท", "กอสอทอชอ" to "กสทช",
        "กอฟอพอ" to "กฟภ", "กอฟอนอ" to "กฟน", "ทอกอสอ" to "ธกส", "ธอกอสอ" to "ธกส",
        "แอดลายน์" to "แอดไลน์", "แอดลาย" to "แอดไลน์", "แอดไล" to "แอดไลน์",
        "ไอดีลาย" to "ไอดีไลน์", "ทักลาย" to "ทักไลน์",
        "แอนนี่เดส" to "anydesk", "เอนี่เดส" to "anydesk", "เอนีเดส" to "anydesk", "แอนนีเดส" to "anydesk",
        "ทีมวิวเวอร์" to "teamviewer", "ทีมวิวเว่อร์" to "teamviewer",
        "เอพีเค" to "apk", "ยูเอสดีที" to "usdt", "เอไอเทรด" to "aiเทรด",
        "คิวอาโค้ด" to "คิวอาร์โค้ด",
    ).sortedByDescending { it.first.length }

    fun preview(text: String, maxChars: Int = 280): String {
        val masked = maskSensitiveDigits(text.trim())
        return if (masked.length <= maxChars) masked else masked.take(maxChars).trimEnd() + "…"
    }
}

/** Pre-computed views of one input text, shared by all analyzers. */
class TextContext(val original: String, val speech: Boolean = false) {
    val normalized: String = TextNormalizer.normalize(original)
    val compact: String = TextNormalizer.compact(normalized).let { if (speech) TextNormalizer.speechFixes(it) else it }
    val latinTokens: Set<String> = TextNormalizer.latinTokens(normalized).let {
        // Spoken forms rewritten to Latin ("เอพีเค" -> apk) must match short Latin terms too.
        if (speech) it + TextNormalizer.latinTokens(compact) else it
    }
    /** Only for speech transcripts (see [TextNormalizer.thaiSoundKey]). */
    val soundKey: String by lazy { TextNormalizer.thaiSoundKey(compact) }
}

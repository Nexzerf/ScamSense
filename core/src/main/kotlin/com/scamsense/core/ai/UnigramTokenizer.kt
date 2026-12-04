package com.scamsense.core.ai

import java.io.BufferedReader

/**
 * SentencePiece Unigram tokenizer for the WangchanBERTa message model, giving the same ids as
 * the model's Hugging Face `tokenizer.json` (checked id-for-id by AiTokenizerParityTest):
 *
 *  1. runs of whitespace and any tab / newline become one space; trailing spaces are dropped
 *  2. spaces become "▁" and each word starts with "▁" (Metaspace, prepend "always")
 *  3. each word is split into the pieces with the highest total log-probability (Viterbi);
 *     a character no piece covers is `<unk>`, and neighbouring `<unk>`s are merged
 *  4. `<s>` … `</s>` around it, cut to [maxLength] ids
 *
 * Special tokens typed into the text are matched before all of this (see [splitSpecial]).
 *
 * The vocabulary is one "piece<TAB>score" line per id, in id order.
 */
class UnigramTokenizer(pieces: List<Pair<String, Double>>) {

    private val ids = HashMap<String, Int>(pieces.size * 2)
    private val scores = DoubleArray(pieces.size)
    private val maxPieceLen: Int
    private val unkScore: Double

    init {
        var maxLen = 1
        var min = Double.MAX_VALUE
        pieces.forEachIndexed { i, (piece, score) ->
            scores[i] = score
            if (score < min) min = score
            // Control pieces ("<s>", "<pad>", …) are never produced from text.
            if (i !in CONTROL_IDS) {
                ids.putIfAbsent(piece, i)
                maxLen = maxOf(maxLen, piece.codePointCount(0, piece.length))
            }
        }
        maxPieceLen = maxLen
        unkScore = min - UNK_PENALTY
    }

    fun encode(text: String, maxLength: Int = MAX_LENGTH): LongArray {
        val out = ArrayList<Int>()
        out += BOS
        for ((segment, special) in splitSpecial(text)) {
            if (out.size >= maxLength - 1) break
            if (special != null) { out += special; continue }
            for (word in words(normalize(segment))) {
                tokenizeWord(word, out)
                if (out.size >= maxLength - 1) break
            }
        }
        val body = out.take(maxLength - 1)
        return (body + EOS).map(Int::toLong).toLongArray()
    }

    /**
     * Special tokens typed in the text ("</s>", "<mask>", …) are cut out first and become their
     * own id, as the reference tokenizer does; "<mask>" also swallows the spaces before it.
     */
    private fun splitSpecial(text: String): List<Pair<String, Int?>> {
        val out = ArrayList<Pair<String, Int?>>()
        var pos = 0
        while (pos < text.length) {
            var at = -1
            var hit: Pair<String, Int>? = null
            for (sp in SPECIALS) {
                val i = text.indexOf(sp.first, pos)
                if (i >= 0 && (at < 0 || i < at || (i == at && sp.first.length > hit!!.first.length))) { at = i; hit = sp }
            }
            if (hit == null) break
            var before = text.substring(pos, at)
            if (hit.first == "<mask>") before = before.trimEnd()
            if (before.isNotEmpty()) out += before to null
            out += hit.first to hit.second
            pos = at + hit.first.length
        }
        if (pos < text.length) out += text.substring(pos) to null
        return out
    }

    /**
     * The reference normalizer, `\s{2,}|[\n\r\t]` -> " " with Unicode whitespace, written out
     * by hand: Android's regex engine (ICU) rejects the Unicode-classes flag Java needs for this.
     */
    private fun normalize(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (!isSpace(c)) { sb.append(c); i++; continue }
            var j = i
            while (j < text.length && isSpace(text[j])) j++
            sb.append(if (j - i >= 2 || c == '\n' || c == '\r' || c == '\t') ' ' else c)
            i = j
        }
        return sb.toString().trimEnd()
    }

    /** Metaspace: "a b" -> ["▁a", "▁b"]. */
    private fun words(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val s = text.replace(' ', META).let { if (it.startsWith(META)) it else META + it }
        val out = ArrayList<String>()
        var start = 0
        for (i in 1 until s.length) if (s[i] == META) { out += s.substring(start, i); start = i }
        out += s.substring(start)
        return out
    }

    private fun tokenizeWord(word: String, out: MutableList<Int>) {
        val cps = word.codePoints().toArray()
        val n = cps.size
        // starts[k] = code-unit offset of code point k, so substrings can be cut directly.
        val starts = IntArray(n + 1)
        for (k in 0 until n) starts[k + 1] = starts[k] + Character.charCount(cps[k])
        val best = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val from = IntArray(n + 1) { -1 }
        val tok = IntArray(n + 1) { -1 }
        best[0] = 0.0
        for (i in 0 until n) {
            if (best[i] == Double.NEGATIVE_INFINITY) continue
            var single = false
            for (len in 1..minOf(maxPieceLen, n - i)) {
                val id = ids[word.substring(starts[i], starts[i + len])] ?: continue
                if (len == 1) single = true
                val score = best[i] + scores[id]
                val end = i + len
                if (from[end] < 0 || score > best[end]) { best[end] = score; from[end] = i; tok[end] = id }
            }
            if (!single) {
                val score = best[i] + unkScore
                if (from[i + 1] < 0 || score > best[i + 1]) { best[i + 1] = score; from[i + 1] = i; tok[i + 1] = UNK }
            }
        }
        val path = ArrayList<Int>()
        var e = n
        while (e > 0) { path += tok[e]; e = from[e] }
        path.reverse()
        // Merge neighbouring <unk>s within this word (not across words).
        path.forEachIndexed { k, id -> if (!(id == UNK && k > 0 && path[k - 1] == UNK)) out += id }
    }

    companion object {
        const val MAX_LENGTH = 128
        private const val BOS = 5
        private const val EOS = 6
        private const val UNK = 3
        private const val UNK_PENALTY = 10.0
        private const val META = '▁'
        private val CONTROL_IDS = setOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 25004)
        private val SPECIALS = listOf(
            "<s>NOTUSED" to 0, "<pad>" to 1, "</s>NOTUSED" to 2, "<unk>" to 3,
            "<s>" to 5, "</s>" to 6, "<_>" to 8, "<mask>" to 25004,
        )

        /** Unicode White_Space (what `\s` means in the reference tokenizer). */
        private fun isSpace(c: Char): Boolean =
            c in '\u0009'..'\u000D' || c == ' ' || c == '\u0085' || c == '\u00A0' || c == '\u1680' ||
                c in '\u2000'..'\u200A' || c == '\u2028' || c == '\u2029' || c == '\u202F' ||
                c == '\u205F' || c == '\u3000'

        fun load(reader: BufferedReader): UnigramTokenizer = reader.useLines { lines ->
            UnigramTokenizer(lines.filter { it.isNotEmpty() }.map {
                val tab = it.lastIndexOf('\t')
                it.substring(0, tab) to it.substring(tab + 1).toDouble()
            }.toList())
        }
    }
}

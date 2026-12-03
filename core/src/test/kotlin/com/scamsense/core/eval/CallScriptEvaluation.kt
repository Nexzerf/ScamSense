package com.scamsense.core.eval

import com.scamsense.core.live.LiveCallMonitor
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whole phone calls, utterance by utterance, through [LiveCallMonitor]: how early does a
 * polished call-centre script get a caution / warning, and do ordinary calls from unknown
 * numbers stay quiet? Also run with typical speech-recognition errors. Development set:
 * floors are regression guards, not unbiased estimates.
 */
class CallScriptEvaluation {

    private data class Call(val id: String, val label: String, val kind: String, val lines: List<String>)

    private fun load(): List<Call> =
        javaClass.getResourceAsStream("/eval/thai_call_scripts_dev.tsv")!!.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { l -> l.split('\t').let { Call(it[0], it[1], it[2], it[3].split(" | ").map(String::trim)) } }

    /** Same deterministic recogniser errors as [SpeechRobustnessTest]. */
    private fun garble(text: String): String {
        val swaps = mapOf('ภ' to 'พ', 'ญ' to 'ย', 'ศ' to 'ส', 'ษ' to 'ส', 'ธ' to 'ท', 'ณ' to 'น', 'ร' to 'ล', 'ข' to 'ค', 'ใ' to 'ไ')
        val sb = StringBuilder()
        var marks = 0
        for (c in text) when {
            c in "่้๊๋์" -> if (++marks % 2 == 0) sb.append(c)
            c in swaps -> sb.append(swaps.getValue(c))
            else -> sb.append(c)
        }
        return sb.toString()
    }

    /** 1-based utterance at which each action first fired (0 = never). */
    private data class Run(val caution: Int, val warn: Int, val hangUp: Int)

    /** Alerts that came from a look at an unfinished sentence (with [partials]). */
    private var midSentence = 0

    /**
     * With [partials], each sentence is also looked at while it is still being spoken (its
     * phrases so far, as the fast engine does every 1.5 s) before the finished sentence.
     */
    private fun run(lines: List<String>, partials: Boolean = false): Run {
        val m = LiveCallMonitor(autoHangUp = true)
        var caution = 0; var warn = 0; var hang = 0
        lines.forEachIndexed { i, t ->
            val words = t.split(' ')
            val early = if (!partials) LiveCallMonitor.Action.NONE else (1 until words.size)
                .map { m.onPartial(words.take(it).joinToString(" ")).action }
                .maxByOrNull { it.ordinal } ?: LiveCallMonitor.Action.NONE
            if (early != LiveCallMonitor.Action.NONE) midSentence++
            val action = m.onTranscript(t).action.takeIf { it.ordinal > early.ordinal } ?: early
            when (action) {
                LiveCallMonitor.Action.CAUTION -> if (caution == 0) caution = i + 1
                LiveCallMonitor.Action.WARN -> { if (caution == 0) caution = i + 1; if (warn == 0) warn = i + 1 }
                LiveCallMonitor.Action.HANG_UP -> { if (caution == 0) caution = i + 1; if (warn == 0) warn = i + 1; hang = i + 1 }
                LiveCallMonitor.Action.NONE -> Unit
            }
        }
        return Run(caution, warn, hang)
    }

    @Test fun evaluate() {
        val calls = load()
        for ((variant, f) in listOf("clean" to { s: String -> s }, "asr-errors" to ::garble, "partials" to { s: String -> s })) {
            midSentence = 0
            val runs = calls.map { it to run(it.lines.map(f), partials = variant == "partials") }
            val scams = runs.filter { it.first.label == "scam" }
            val normal = runs.filter { it.first.label == "normal" }
            val cautioned = scams.count { it.second.caution > 0 }
            val warned = scams.count { it.second.warn > 0 }
            // How much of the call had gone by when the first alert came (fraction of its utterances).
            val share = scams.filter { it.second.caution > 0 }.map { it.second.caution.toDouble() / it.first.lines.size }.average()
            val falseCaution = normal.count { it.second.caution > 0 }
            val falseWarn = normal.count { it.second.warn > 0 }
            println("CALLS[$variant] scams=${scams.size} caution=$cautioned warn=$warned firstAlertAt=%.0f%% of call | normal=${normal.size} falseCaution=$falseCaution falseWarn=$falseWarn midSentenceAlerts=$midSentence"
                .format(share * 100))
            runs.forEach { (c, r) -> println("  ${c.id} ${c.kind.padEnd(16)} lines=${c.lines.size} caution@${r.caution} warn@${r.warn} hangup@${r.hangUp}") }
            // Looking at unfinished sentences must not add false warnings.
            if (variant == "partials") assertTrue("false warnings with partials $falseWarn", falseWarn <= MAX_FALSE_WARN)
            if (variant == "clean") {
                assertTrue("cautioned $cautioned", cautioned >= MIN_CAUTIONED)
                assertTrue("warned $warned", warned >= MIN_WARNED)
                assertTrue("false warnings $falseWarn", falseWarn <= MAX_FALSE_WARN)
            }
        }
    }

    private companion object {
        // Measured: cautioned 14/14, warned 13/14, first alert at 47% of the call, false warnings 0/14,
        // false cautions 3/14 (a real police call, a power-cut notice, the village headman).
        // Before the call-script rules and early caution: 14/14, 10/14, 69%, 0/14, 2/14.
        const val MIN_CAUTIONED = 14
        const val MIN_WARNED = 12
        const val MAX_FALSE_WARN = 0
    }
}

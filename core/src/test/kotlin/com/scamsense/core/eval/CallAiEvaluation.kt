package com.scamsense.core.eval

import com.scamsense.core.ai.OnnxMessageModel
import com.scamsense.core.engine.ScamAnalyzer
import com.scamsense.core.live.LiveCallMonitor
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Whole calls through [LiveCallMonitor], rules alone and rules + the AI model's call head
 * (model v2 or later, `-PaiModel=<dir>`).
 *
 * - `thai_call_ai_heldout.tsv`: synthetic calls from 8 families (4 scam, 4 normal) the call
 *   head never saw in training, as written and as heard through TTS -> phone line -> Zipformer.
 * - `thai_call_scripts_dev.tsv` (+ `_asr`): the call-script development set. Its false alarms
 *   were looked at while building the training data, so it is a development set, not a test.
 */
class CallAiEvaluation {

    private data class Call(val label: String, val family: String, val lines: List<String>)

    private fun read(name: String, variant: String?): List<Call> =
        javaClass.getResourceAsStream("/eval/$name")!!.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
            .filter { variant == null || it[3] == variant }
            .map { Call(it[1], it[2], it.last().split(" | ").map(String::trim).filter { l -> l.isNotEmpty() && l != "-" }) }

    private data class Score(val scams: Int, val caught: Int, val warned: Int, val share: Double, val normal: Int, val falseCaution: Int, val falseWarn: Int)

    private fun score(calls: List<Call>, analyzer: ScamAnalyzer): Score {
        var caught = 0; var warned = 0; var fc = 0; var fw = 0; val shares = ArrayList<Double>()
        for (c in calls) {
            val m = LiveCallMonitor(analyzer = analyzer, autoHangUp = true)
            var first = 0; var warn = false
            c.lines.forEachIndexed { i, t ->
                val a = m.onTranscript(t).action
                if (a != LiveCallMonitor.Action.NONE && first == 0) first = i + 1
                if (a.ordinal >= LiveCallMonitor.Action.WARN.ordinal) warn = true
            }
            if (c.label == "scam") {
                if (first > 0) { caught++; shares += first.toDouble() / c.lines.size }
                if (warn) warned++
            } else {
                if (first > 0) fc++
                if (warn) fw++
            }
        }
        val scams = calls.count { it.label == "scam" }
        return Score(scams, caught, warned, shares.average().takeIf { !it.isNaN() } ?: 0.0, calls.size - scams, fc, fw)
    }

    private fun Score.line() = "scam alerted $caught/$scams (warn $warned) first alert at %.0f%% of call | normal alerted $falseCaution/$normal (warn $falseWarn)".format(share * 100)

    @Test fun evaluate() {
        val dir = File(System.getProperty("aiModel").orEmpty())
        assumeTrue("set -PaiModel=<dir>", File(dir, "model.int8.onnx").isFile)
        OnnxMessageModel(File(dir, "model.int8.onnx"), File(dir, "vocab.tsv"), threads = 4).use { model ->
            assumeTrue("model has no call head (v1)", model.hasCallHead)
            val sets = listOf(
                "heldout clean" to read("thai_call_ai_heldout.tsv", "clean"),
                "heldout asr" to read("thai_call_ai_heldout.tsv", "asr"),
                "dev clean" to read("thai_call_scripts_dev.tsv", null),
                "dev asr" to read("thai_call_scripts_dev_asr.tsv", null),
            )
            val rules = ScamAnalyzer(); val hybrid = ScamAnalyzer(messageModel = { model })
            for ((name, calls) in sets) {
                val r = score(calls, rules); val h = score(calls, hybrid)
                println("CALLAI[$name] rules: ${r.line()}")
                println("CALLAI[$name] +AI  : ${h.line()}")
                if (name.startsWith("heldout")) {
                    assertTrue("$name: AI must catch more scams", h.caught >= r.caught)
                    assertTrue("$name: too many false alarms", h.falseCaution - r.falseCaution <= h.normal / 8)
                    assertTrue("$name: the model alone must never raise a warning", h.falseWarn == r.falseWarn)
                }
            }
        }
    }

    /**
     * Policy study (prints only): per line, what the rules alone do and what the call head
     * scores, then a few ways to combine them. "early" = a rules caution that came only from
     * the early-caution titles (risk level still SAFE).
     */
    @Test fun policies() {
        val dir = File(System.getProperty("aiModel").orEmpty())
        assumeTrue("set -PaiModel=<dir>", File(dir, "model.int8.onnx").isFile)
        OnnxMessageModel(File(dir, "model.int8.onnx"), File(dir, "vocab.tsv"), threads = 4).use { model ->
            assumeTrue(model.hasCallHead)
            data class L(val rule: Int, val early: Boolean, val p: Float, val p6: Float) // rule: 0 none, 1 caution, 2 warn+
            val sets = listOf(
                "heldout clean" to read("thai_call_ai_heldout.tsv", "clean"),
                "heldout asr" to read("thai_call_ai_heldout.tsv", "asr"),
                "dev clean" to read("thai_call_scripts_dev.tsv", null),
                "dev asr" to read("thai_call_scripts_dev_asr.tsv", null),
            )
            for ((name, calls) in sets) {
                val per = calls.map { c ->
                    val m = LiveCallMonitor(analyzer = ScamAnalyzer(), autoHangUp = true)
                    val kept = ArrayList<String>()
                    var level = 0; var early = false
                    c.label to c.lines.mapNotNull { raw ->
                        val u = m.onTranscript(raw)
                        val t = LiveCallMonitor.clean(raw) ?: return@mapNotNull null
                        kept += t
                        if (u.action != LiveCallMonitor.Action.NONE) {
                            val r = if (u.action == LiveCallMonitor.Action.CAUTION) 1 else 2
                            if (r > level) { level = r; early = r == 1 && u.result?.level == com.scamsense.core.engine.RiskLevel.SAFE }
                        }
                        L(level, early, model.callScore(kept.takeLast(12).joinToString(" ")), model.callScore(kept.takeLast(6).joinToString(" ")))
                    }
                }
                fun run(label: String, alert: (L) -> Boolean) {
                    var caught = 0; var fa = 0; val at = ArrayList<Double>(); var nS = 0; var nN = 0
                    for ((lab, ls) in per) {
                        val i = ls.indexOfFirst(alert)
                        if (lab == "scam") { nS++; if (i >= 0) { caught++; at += (i + 1.0) / ls.size } } else { nN++; if (i >= 0) fa++ }
                    }
                    println("POLICY[$name] %-34s scam %d/%d at %.0f%% | normal %d/%d".format(label, caught, nS, (at.average().takeIf { !it.isNaN() } ?: 0.0) * 100, fa, nN))
                }
                run("rules") { it.rule > 0 }
                for (t in listOf(0.5f, 0.7f, 0.9f)) run("rules or AI>=$t") { it.rule > 0 || it.p >= t }
                for (v in listOf(0.1f, 0.3f)) for (t in listOf(0.7f, 0.9f))
                    run("early needs AI>=$v, or AI>=$t") { (it.rule > 0 && !(it.early && it.p < v)) || it.p >= t }
                run("AI>=0.5 only") { it.p >= 0.5f }
                for (t in listOf(0.5f, 0.7f, 0.9f)) run("AI6>=$t only") { it.p6 >= t }
                for (t in listOf(0.5f, 0.7f, 0.9f)) run("rules or AI6>=$t") { it.rule > 0 || it.p6 >= t }
                run("early needs AI6>=0.1, or AI6>=0.9") { (it.rule > 0 && !(it.early && it.p6 < 0.1f)) || it.p6 >= 0.9f }
            }
        }
    }
}

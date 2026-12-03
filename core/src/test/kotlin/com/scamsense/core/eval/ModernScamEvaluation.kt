package com.scamsense.core.eval

import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.ScamAnalyzer
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Newer scam types (task jobs, crypto, elder-welfare via LINE, screen sharing / QR approval) and
 * speech-style transcripts with spoken acronyms ("ปอปองอ" = ปปง.). This is a development set:
 * the rules were written against it, so its numbers are not an unbiased estimate. Its floors
 * are regression guards; the held-out [BenchmarkEvaluation] guards false alarms.
 */
class ModernScamEvaluation {

    private val analyzer = ScamAnalyzer()

    private data class Item(val id: String, val label: String, val category: String, val speech: Boolean, val text: String)

    private fun load(): List<Item> =
        javaClass.getResourceAsStream("/eval/thai_modern_scams_dev.tsv")!!.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line -> line.split('\t').let { Item(it[0], it[1], it[2], it[3] == "speech", it[4]) } }

    private fun level(i: Item): Pair<RiskLevel, Int> =
        (analyzer.analyze(CheckType.MESSAGE, i.text, speech = i.speech) as AnalysisOutcome.Success).result.let { it.level to it.score }

    @Test fun evaluate() {
        val items = load()
        val results = items.map { it to level(it) }
        val scams = results.filter { it.first.label == "scam" }
        val benign = results.filter { it.first.label == "benign" }
        val recall = scams.count { it.second.first != RiskLevel.SAFE }.toDouble() / scams.size
        val dangerous = scams.count { it.second.first == RiskLevel.DANGEROUS }.toDouble() / scams.size
        val fpr = benign.count { it.second.first != RiskLevel.SAFE }.toDouble() / benign.size
        println("MODERN n=%d recall=%.3f dangerous=%.3f fpr=%.3f".format(items.size, recall, dangerous, fpr))
        results.forEach { (i, r) -> println("  ${i.id} ${i.label} ${i.category} ${r.first} ${r.second}") }
        assertTrue("recall $recall", recall >= MIN_RECALL)
        assertTrue("dangerous $dangerous", dangerous >= MIN_DANGEROUS)
        assertTrue("false-positive rate $fpr", fpr <= MAX_FPR)
    }

    private companion object {
        // Measured: recall 1.000, dangerous 0.708, false-positive rate 0.083 (before these rules: 0.583 / 0.333 / 0.125).
        const val MIN_RECALL = 0.95
        const val MIN_DANGEROUS = 0.65
        const val MAX_FPR = 0.10
    }
}

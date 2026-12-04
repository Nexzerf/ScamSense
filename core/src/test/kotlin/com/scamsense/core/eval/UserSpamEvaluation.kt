package com.scamsense.core.eval

import com.scamsense.core.ai.OnnxMessageModel
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.ScamAnalyzer
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Real gambling and premium-SMS spam (thai_sms_spam_user_dev.tsv): disguised spellings
 * ("สิ้uเดือu", "แ̤ต̤ก̤ง่าย") and "กด *168# สมัคร… 3บ/ขค" subscriptions. A development set:
 * the rules were written against it, so the floors below are regression guards only.
 * With -PaiModel=<dir> it also prints rules + AI.
 */
class UserSpamEvaluation {

    private data class Item(val id: String, val category: String, val text: String)

    private fun load(): List<Item> =
        javaClass.getResourceAsStream("/eval/thai_sms_spam_user_dev.tsv")!!.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line -> line.split('\t').let { Item(it[0], it[2], it[4].replace("\\n", "\n")) } }

    private fun run(analyzer: ScamAnalyzer, items: List<Item>, tag: String): Double {
        var flagged = 0
        items.forEach { i ->
            val r = (analyzer.analyze(CheckType.MESSAGE, i.text) as AnalysisOutcome.Success).result
            if (r.level != RiskLevel.SAFE) flagged++
            println("  $tag ${i.id} ${i.category} ${r.level} ${r.score} ${r.signals.filter { it.weight > 0 }.joinToString(" | ") { it.title }}")
        }
        val rate = flagged.toDouble() / items.size
        println("USERSPAM $tag flagged=%d/%d (%.3f)".format(flagged, items.size, rate))
        return rate
    }

    @Test fun evaluate() {
        val items = load()
        val rules = run(ScamAnalyzer(), items, "rules")
        val dir = System.getProperty("aiModel").orEmpty()
        if (dir.isNotEmpty() && File(dir, "model.int8.onnx").isFile) {
            OnnxMessageModel(File(dir, "model.int8.onnx"), File(dir, "vocab.tsv")).use { m ->
                run(ScamAnalyzer(messageModel = { m }), items, "rules+ai")
            }
        }
        assertTrue("rules flagged $rules", rules >= MIN_FLAGGED)
    }

    private companion object {
        const val MIN_FLAGGED = 0.95
    }
}

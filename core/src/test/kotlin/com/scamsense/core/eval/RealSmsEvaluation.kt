package com.scamsense.core.eval

import com.scamsense.core.ai.OnnxMessageModel
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.ScamAnalyzer
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Real Thai SMS (Rangsit University study set: scam / ok / otp / spam, one "label|text" per
 * line). Not in this repository (no licence stated), so it only runs with
 * `-PrealSms=<dir>`; `-PrealSmsOut=<file>` also writes every verdict as TSV.
 */
class RealSmsEvaluation {

    @Test fun evaluate() {
        val dir = System.getProperty("realSms").orEmpty()
        assumeTrue("set -PrealSms=<dir> to run", dir.isNotBlank() && File(dir).isDirectory)
        // `-PaiModel=<dir>` adds the downloaded message model, as in the app.
        val aiDir = File(System.getProperty("aiModel").orEmpty())
        val model = if (File(aiDir, "model.int8.onnx").isFile) OnnxMessageModel(File(aiDir, "model.int8.onnx"), File(aiDir, "vocab.tsv"), threads = 4) else null
        val analyzer = ScamAnalyzer(messageModel = { model })
        println("REALSMS model=${model != null}")
        val out = StringBuilder("file\tlevel\tscore\ttop\ttext\n")
        for (name in listOf("scam", "ok", "otp", "spam")) {
            val lines = File(dir, "$name.txt").readLines(Charsets.UTF_8).map { it.substringAfter('|').trim() }.filter { it.isNotBlank() }
            val levels = lines.map { t ->
                val r = (analyzer.analyze(CheckType.MESSAGE, t) as? AnalysisOutcome.Success)?.result
                val level = r?.level ?: RiskLevel.SAFE
                out.append("$name\t$level\t${r?.score ?: 0}\t${r?.signals?.firstOrNull { it.weight > 0 }?.title.orEmpty()}\t${t.replace('\t', ' ')}\n")
                level
            }
            val flagged = levels.count { it != RiskLevel.SAFE }
            val dangerous = levels.count { it == RiskLevel.DANGEROUS }
            println("REALSMS $name n=${lines.size} flagged=%.3f dangerous=%.3f".format(flagged.toDouble() / lines.size, dangerous.toDouble() / lines.size))
            // The half that was never looked at while changing rules (see docs/evaluation/REAL_SMS.md).
            val test = lines.indices.filter { isTestHalf(lines[it]) }.map { levels[it] }
            println("REALSMS-TEST $name n=${test.size} flagged=%.3f dangerous=%.3f".format(
                test.count { it != RiskLevel.SAFE }.toDouble() / test.size, test.count { it == RiskLevel.DANGEROUS }.toDouble() / test.size))
        }
        // Also the repository's own sets, so other detectors can be compared message by message.
        for (set in listOf("thai_scam_benchmark", "thai_modern_scams_dev")) {
            javaClass.getResourceAsStream("/eval/$set.tsv")!!.bufferedReader(Charsets.UTF_8).readLines()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .forEach { l ->
                    val p = l.split('\t')
                    val speech = set == "thai_modern_scams_dev" && p[3] == "speech"
                    val r = (analyzer.analyze(CheckType.MESSAGE, p.last(), speech = speech) as? AnalysisOutcome.Success)?.result
                    out.append("$set:${p[1]}\t${r?.level ?: RiskLevel.SAFE}\t${r?.score ?: 0}\t${r?.signals?.firstOrNull { it.weight > 0 }?.title.orEmpty()}\t${p.last()}\n")
                }
        }
        model?.close()
        System.getProperty("realSmsOut").orEmpty().takeIf { it.isNotBlank() }?.let { File(it).writeText(out.toString()) }
    }

    /** Fixed split: sha1(text) is odd -> test half, even -> dev half. */
    private fun isTestHalf(text: String): Boolean =
        java.security.MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8)).last().toInt() and 1 == 1
}

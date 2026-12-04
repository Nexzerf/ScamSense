package com.scamsense.core.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * The Kotlin tokenizer + ONNX Runtime pipeline against the Python reference (Hugging Face
 * tokenizer, onnxruntime 1.17.1): same token ids and the same scam probability.
 *
 * `ai_model_reference.tsv` holds the repository's own test sets plus awkward inputs (spacing,
 * emoji, other scripts, very long text). Runs with `-PaiModel=<dir>` (model.int8.onnx +
 * vocab.tsv, as the app downloads them); a `ref_*.tsv` there is checked too.
 */
class AiModelParityTest {

    private val dir = File(System.getProperty("aiModel").orEmpty())

    private data class Ref(val text: String, val ids: LongArray, val prob: Float)

    private fun refs(lines: List<String>) = lines.filter { it.isNotBlank() }.map { l ->
        val (t, ids, p) = l.split('\t')
        Ref((Json.parseToJsonElement(t) as JsonPrimitive).jsonPrimitive.content, ids.split(' ').map(String::toLong).toLongArray(), p.toFloat())
    }

    private fun allRefs(): List<Ref> {
        val own = refs(javaClass.getResourceAsStream("/eval/ai_model_reference.tsv")!!.bufferedReader(Charsets.UTF_8).readLines())
        val local = dir.listFiles { f -> f.name.startsWith("ref_") && f.name.endsWith(".tsv") }.orEmpty()
            .flatMap { refs(it.readLines(Charsets.UTF_8)) }
        return own + local
    }

    @Test fun tokenizerGivesTheSameIds() {
        assumeTrue("set -PaiModel=<dir>", File(dir, "vocab.tsv").isFile)
        val tok = File(dir, "vocab.tsv").bufferedReader(Charsets.UTF_8).let(UnigramTokenizer::load)
        val bad = allRefs().filter { !tok.encode("Sender: SMS | " + it.text).contentEquals(it.ids) }
        bad.take(5).forEach { println("MISMATCH ${it.text.take(60)}\n  want ${it.ids.toList()}\n  got  ${tok.encode("Sender: SMS | " + it.text).toList()}") }
        assertEquals("token id mismatches", 0, bad.size)
    }

    /** The app's self-test text (MessageAi.PROBE): rules alone say safe, rules + model do not. */
    @Test fun selfTestTextNeedsTheModel() {
        assumeTrue("set -PaiModel=<dir>", File(dir, "model.int8.onnx").isFile)
        val probe = "รับสมัครพนักงานรีวิวโรงแรม ทำผ่านมือถือ ได้เงินทุกวัน โอนค่าสมัครสมาชิก 500 บาทก่อนเริ่มงาน"
        fun level(a: com.scamsense.core.engine.ScamAnalyzer) =
            (a.analyze(com.scamsense.core.engine.CheckType.MESSAGE, probe) as com.scamsense.core.engine.AnalysisOutcome.Success).result.level
        OnnxMessageModel(File(dir, "model.int8.onnx"), File(dir, "vocab.tsv")).use { m ->
            assertTrue(m.score(probe) > 0.9f)
            assertEquals(com.scamsense.core.engine.RiskLevel.SAFE, level(com.scamsense.core.engine.ScamAnalyzer()))
            assertEquals(com.scamsense.core.engine.RiskLevel.SUSPICIOUS, level(com.scamsense.core.engine.ScamAnalyzer(messageModel = { m })))
        }
    }

    @Test fun modelGivesTheSameProbability() {
        assumeTrue("set -PaiModel=<dir>", File(dir, "model.int8.onnx").isFile)
        OnnxMessageModel(File(dir, "model.int8.onnx"), File(dir, "vocab.tsv"), threads = 4).use { m ->
            val refs = allRefs()
            val t0 = System.nanoTime()
            val worst = refs.maxOf { abs(m.scamProbability(it.text)!! - it.prob) }
            println("AIMODEL n=${refs.size} max|diff|=$worst ${(System.nanoTime() - t0) / 1_000_000 / refs.size} ms/msg")
            assertTrue("max diff $worst", worst < 0.002f)
        }
    }

    /** Model v2's call head (output "call_logits"), including windows past 128 tokens (newest words kept). */
    @Test fun callHeadGivesTheSameProbability() {
        assumeTrue("set -PaiModel=<dir>", File(dir, "model.int8.onnx").isFile)
        OnnxMessageModel(File(dir, "model.int8.onnx"), File(dir, "vocab.tsv")).use { m ->
            assumeTrue("model has no call head (v1)", m.hasCallHead)
            val rows = javaClass.getResourceAsStream("/eval/call_ai_reference.tsv")!!.bufferedReader(Charsets.UTF_8).readLines()
                .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
            assertTrue(rows.any { it[1].toInt() > 128 })
            val worst = rows.maxOf { abs(m.callScore(it[2]) - it[0].toFloat()) }
            println("CALL-HEAD parity n=${rows.size} max|diff|=$worst")
            assertTrue("max diff $worst", worst < 1e-4f)
        }
    }
}

package com.scamsense.core.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.LongBuffer
import kotlin.math.exp

/** A learned "is this message a scam" score, used next to the keyword rules. */
fun interface MessageModel {
    /** Probability (0..1) that [text] is a scam message, or null if it could not be scored. */
    fun scamProbability(text: String): Float?

    /**
     * Probability (0..1) that the recent lines of a phone call ([window], speech-to-text, the
     * caller's side) are a scam script; null when the model has no call head or failed.
     */
    fun callScamProbability(window: String): Float? = null
}

/**
 * Thai SMS scam classifier: WangchanBERTa fine-tuned by CyberSense
 * (FRAMERIA/cybersense-wangchanberta, CC-BY-SA-4.0), converted to ONNX with int8 weights.
 * Runs on ONNX Runtime (the same library sherpa-onnx already loads for speech).
 *
 * The model was trained on "Sender: <name> | <text>"; the sender is not known here, so
 * "SMS" is used as its model card says.
 */
class OnnxMessageModel(modelFile: File, vocabFile: File, threads: Int = 2) : MessageModel, Closeable {

    private val env = OrtEnvironment.getEnvironment()
    private val tokenizer = vocabFile.bufferedReader(Charsets.UTF_8).let(UnigramTokenizer::load)
    private val session: OrtSession = OrtSession.SessionOptions().use { opts ->
        opts.setIntraOpNumThreads(threads)
        opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        env.createSession(modelFile.absolutePath, opts)
    }

    /** True when the file also has the call-transcript head (model v2, output "call_logits"). */
    val hasCallHead: Boolean = CALL_OUTPUT in session.outputNames

    override fun scamProbability(text: String): Float? = runCatching { score(text) }.getOrNull()

    override fun callScamProbability(window: String): Float? =
        if (!hasCallHead) null else runCatching { callScore(window) }.getOrNull()

    /**
     * Scores the end of a call transcript. Past 128 tokens the newest words are kept (after
     * "<s>Sender: SMS | "), as the call head was trained.
     */
    fun callScore(window: String): Float {
        val all = tokenizer.encode("$PREFIX$window", maxLength = Int.MAX_VALUE)
        val ids = if (all.size <= UnigramTokenizer.MAX_LENGTH) all else {
            val head = tokenizer.encode(PREFIX).let { it.copyOf(it.size - 1) }
            head + all.copyOfRange(all.size - (UnigramTokenizer.MAX_LENGTH - head.size), all.size)
        }
        return run(ids, CALL_OUTPUT)
    }

    /** Like [scamProbability], but a failure is thrown, so callers can report why. */
    fun score(text: String): Float = run(tokenizer.encode("$PREFIX$text"), SMS_OUTPUT)

    private fun run(ids: LongArray, output: String): Float {
        val shape = longArrayOf(1, ids.size.toLong())
        OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { input ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1L }), shape).use { mask ->
                session.run(mapOf("input_ids" to input, "attention_mask" to mask), setOf(output)).use { out ->
                    @Suppress("UNCHECKED_CAST")
                    val logits = (out[output].get().value as Array<FloatArray>)[0]
                    return softmaxScam(logits)
                }
            }
        }
    }

    override fun close() = session.close()

    companion object {
        private const val PREFIX = "Sender: SMS | "
        private const val SMS_OUTPUT = "logits"
        private const val CALL_OUTPUT = "call_logits"

        fun softmaxScam(logits: FloatArray): Float {
            val m = maxOf(logits[0], logits[1])
            val a = exp((logits[0] - m).toDouble())
            val b = exp((logits[1] - m).toDouble())
            return (b / (a + b)).toFloat()
        }
    }
}

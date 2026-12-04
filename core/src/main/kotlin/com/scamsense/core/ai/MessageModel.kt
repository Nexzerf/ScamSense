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

    override fun scamProbability(text: String): Float? = runCatching { score(text) }.getOrNull()

    /** Like [scamProbability], but a failure is thrown, so callers can report why. */
    fun score(text: String): Float {
        val ids = tokenizer.encode("$PREFIX$text")
        val shape = longArrayOf(1, ids.size.toLong())
        OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { input ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1L }), shape).use { mask ->
                session.run(mapOf("input_ids" to input, "attention_mask" to mask)).use { out ->
                    @Suppress("UNCHECKED_CAST")
                    val logits = (out[0].value as Array<FloatArray>)[0]
                    return softmaxScam(logits)
                }
            }
        }
    }

    override fun close() = session.close()

    companion object {
        private const val PREFIX = "Sender: SMS | "

        fun softmaxScam(logits: FloatArray): Float {
            val m = maxOf(logits[0], logits[1])
            val a = exp((logits[0] - m).toDouble())
            val b = exp((logits[1] - m).toDouble())
            return (b / (a + b)).toFloat()
        }
    }
}

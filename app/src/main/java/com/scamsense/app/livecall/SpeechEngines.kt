package com.scamsense.app.livecall

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.io.Closeable
import java.io.File

/** One utterance (16 kHz mono float PCM) in, Thai text out. Blocking; call off the main thread. */
interface SpeechToText : Closeable {
    fun transcribe(pcm: FloatArray): String
}

/** Picks the engine for a model: whisper.cpp for Thonburian, sherpa-onnx for the Thai Zipformer. */
object SpeechEngines {

    fun isAvailable(model: WhisperModel): Boolean = when (model.engine) {
        WhisperModel.Engine.WHISPER -> WhisperNative.isAvailable
        WhisperModel.Engine.ZIPFORMER -> ZipformerEngine.isAvailable
    }

    fun load(context: Context, model: WhisperModel): SpeechToText? = runCatching {
        val path = WhisperModels.file(context, model)
        when (model.engine) {
            WhisperModel.Engine.WHISPER -> WhisperNative.load(path.path)?.let { w ->
                object : SpeechToText {
                    override fun transcribe(pcm: FloatArray) = w.transcribe(pcm, "th")
                    override fun close() = w.close()
                }
            }
            WhisperModel.Engine.ZIPFORMER -> ZipformerEngine.load(path, context)
        }
    }.getOrNull()
}

/**
 * Thai Zipformer transducer (k2-fsa icefall, trained on GigaSpeech2 Thai), run by sherpa-onnx.
 * A model built for speech recognition rather than 30-second subtitles: it handles a few
 * seconds of speech in a fraction of the time Whisper needs.
 */
class ZipformerEngine private constructor(private val recognizer: OfflineRecognizer) : SpeechToText {

    override fun transcribe(pcm: FloatArray): String {
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(pcm, SAMPLE_RATE)
            recognizer.decode(stream)
            recognizer.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    override fun close() = recognizer.release()

    companion object {
        private const val SAMPLE_RATE = 16_000
        const val ENCODER = "encoder.int8.onnx"
        const val DECODER = "decoder.int8.onnx"
        const val JOINER = "joiner.int8.onnx"
        const val TOKENS = "tokens.txt"
        val FILES = listOf(ENCODER, DECODER, JOINER, TOKENS)

        /** The native library ships for ARM phones only (not x86 emulators). */
        val isAvailable: Boolean = runCatching { System.loadLibrary("sherpa-onnx-jni"); true }.getOrDefault(false)

        /** Scam words the recogniser listens for harder (beam search + contextual biasing). */
        private const val HOTWORDS = "hotwords.txt"
        /** The model's BPE pieces (exported from its bpe.model), needed to encode the hotwords. */
        private const val BPE_VOCAB = "bpe.vocab"
        const val HOTWORDS_SCORE = 2.5f

        fun load(dir: File, context: android.content.Context? = null): ZipformerEngine? {
            if (!isAvailable || FILES.any { !File(dir, it).isFile }) return null
            // Shipped in the APK (assets/zipformer); sherpa-onnx reads plain files.
            val biased = context != null && runCatching {
                for (name in listOf(HOTWORDS, BPE_VOCAB)) {
                    context.assets.open("zipformer/$name").use { i -> File(dir, name).outputStream().use { o -> i.copyTo(o) } }
                }
            }.isSuccess
            return (if (biased) create(dir, hotwords = true) else null) ?: create(dir, hotwords = false)
        }

        /**
         * ~100 scam phrases (docs/LIVE_CALL.md lists the sources). Measured on 20 synthesized scam
         * sentences + 15 ordinary ones (phone band, with and without noise): beam search with
         * these hotwords at score 2.5 transcribed 3–5 more scam keywords of 52 than greedy
         * decoding in every condition, never put a hotword into an ordinary sentence, and the
         * analyzer flagged 16 instead of 14 of the 20 scam sentences (clean), at the same speed.
         */
        /**
         * Measured (26 min of Thai speech, hotword beam search): 1 thread RTF 0.032, 2 threads 0.025,
         * 3 threads 0.025, 4 threads 0.026. More than two threads only adds heat and takes CPU from
         * the call itself, and on big.LITTLE phones the extra threads land on slow cores.
         */
        private const val THREADS = 2

        private fun create(dir: File, hotwords: Boolean): ZipformerEngine? {
            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = File(dir, ENCODER).path,
                        decoder = File(dir, DECODER).path,
                        joiner = File(dir, JOINER).path,
                    ),
                    tokens = File(dir, TOKENS).path,
                    numThreads = THREADS,
                    debug = false,
                    provider = "cpu",
                    modelType = "transducer",
                    modelingUnit = if (hotwords) "bpe" else "",
                    bpeVocab = if (hotwords) File(dir, BPE_VOCAB).path else "",
                ),
                decodingMethod = if (hotwords) "modified_beam_search" else "greedy_search",
                maxActivePaths = 4,
                hotwordsFile = if (hotwords) File(dir, HOTWORDS).path else "",
                hotwordsScore = HOTWORDS_SCORE,
            )
            return runCatching { ZipformerEngine(OfflineRecognizer(null, config)) }.getOrNull()
        }
    }
}

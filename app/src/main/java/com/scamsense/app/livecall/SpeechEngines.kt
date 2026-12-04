package com.scamsense.app.livecall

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

        /**
         * Scam words the recogniser listens for harder (beam search + contextual biasing). Each
         * line is "phrase :score": 3.0 for phrases only scammers use (อายัดบัญชี, บัญชีม้า, รหัสโอทีพี),
         * 2.5 for most, 1.5 for words ordinary callers say too (ศาล, พัสดุ, ลงทุน). Spelt as the
         * model's pieces are ("ํา", not "ำ"): sherpa-onnx gives no error for a piece it cannot find.
         */
        private const val HOTWORDS = "hotwords.txt"
        /** The model's BPE pieces (exported from its bpe.model), needed to encode the hotwords. */
        private const val BPE_VOCAB = "bpe.vocab"
        /** For a line without its own score (every shipped line has one). */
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
         * ~100 scam phrases (docs/LIVE_CALL.md lists the sources and measurements). Measured on 24
         * synthesized scam sentences + 20 ordinary ones (phone band; clean, white and babble noise):
         * greedy decoding transcribed 110 of 186 scam keywords, one score of 2.5 for all 117, the
         * per-phrase scores 120; no setting put a hotword into an ordinary sentence; same speed.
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

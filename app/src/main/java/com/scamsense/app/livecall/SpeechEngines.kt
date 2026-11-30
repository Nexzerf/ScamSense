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
            WhisperModel.Engine.ZIPFORMER -> ZipformerEngine.load(path)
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

        fun load(dir: File): ZipformerEngine? {
            if (!isAvailable || FILES.any { !File(dir, it).isFile }) return null
            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = File(dir, ENCODER).path,
                        decoder = File(dir, DECODER).path,
                        joiner = File(dir, JOINER).path,
                    ),
                    tokens = File(dir, TOKENS).path,
                    numThreads = WhisperNative.defaultThreads(),
                    debug = false,
                    provider = "cpu",
                    modelType = "transducer",
                ),
                decodingMethod = "greedy_search",
            )
            return runCatching { ZipformerEngine(OfflineRecognizer(null, config)) }.getOrNull()
        }
    }
}

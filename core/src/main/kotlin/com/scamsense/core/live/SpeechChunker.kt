package com.scamsense.core.live

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Splits a live 16 kHz mono PCM stream (the caller's side of a phone call) into short
 * utterances for speech-to-text, so transcription can run *during* the call.
 *
 * A simple energy voice-activity detector with an adaptive noise floor:
 *  - an utterance ends after [endSilenceMs] of silence, or is cut at [maxSegmentMs]
 *    (keeping [overlapMs] of audio so a word on the boundary is not lost);
 *  - utterances with less than [minSpeechMs] of speech are dropped (clicks, breaths).
 *
 * Pure Kotlin, allocation-light, unit-tested on the JVM.
 */
class SpeechChunker(
    private val sampleRate: Int = 16_000,
    private val frameMs: Int = 20,
    private val endSilenceMs: Int = 650,
    private val maxSegmentMs: Int = 7_000,
    private val minSpeechMs: Int = 500,
    private val overlapMs: Int = 400,
    /**
     * A frame counts as speech when it is this many times louder than the tracked noise
     * floor. 2.0 (was 3.0): measured on a simulated noisy call, 3.0 dropped most of the
     * caller's speech once background noise was within ~10 dB of it (white noise: 13.5 of
     * 49 s kept; talkers at 5 dB: nothing), while 2.0 kept it all and still ignores steady
     * noise on its own.
     */
    private val speechRatio: Double = 2.0,
) {
    private val frameLen = sampleRate * frameMs / 1000
    private val pending = ShortArray(frameLen)
    private var pendingLen = 0

    private val segment = ArrayList<ShortArray>()
    private var speechFrames = 0
    private var silenceFrames = 0
    private var inSpeech = false
    private var noiseFloor = 300.0
    /** Frame energies of the last second (ring buffer), for the quietest-frame rule. */
    private val recent = DoubleArray(1000 / frameMs)
    private var recentCount = 0

    /** Feed raw samples; returns finished utterances as float PCM in [-1, 1]. */
    fun feed(samples: ShortArray, length: Int = samples.size): List<FloatArray> {
        val out = ArrayList<FloatArray>(1)
        var i = 0
        while (i < length) {
            val n = minOf(frameLen - pendingLen, length - i)
            System.arraycopy(samples, i, pending, pendingLen, n)
            pendingLen += n
            i += n
            if (pendingLen == frameLen) {
                onFrame(pending.copyOf())?.let(out::add)
                pendingLen = 0
            }
        }
        return out
    }

    /** Length of the utterance still being spoken at the last [duePartial] (ms). */
    private var lastPartialMs = 0

    /**
     * A copy of the utterance still being spoken, once it holds at least [minSpeechMs] of speech
     * and has grown by [everyMs] since the last copy; otherwise null. Lets a fast recogniser
     * look at a long sentence before the speaker pauses (the finished utterance still comes
     * from [feed]). Call after each [feed].
     */
    fun duePartial(everyMs: Int = 1_500, minSpeechMs: Int = 1_000): FloatArray? {
        if (!inSpeech) return null
        val length = segment.size * frameMs
        if (speechFrames * frameMs < minSpeechMs || length - lastPartialMs < everyMs) return null
        lastPartialMs = length
        return toFloats()
    }

    /** Call when the stream ends (call hung up) to flush a final utterance. */
    fun flush(): FloatArray? = emit(force = true)

    private fun onFrame(frame: ShortArray): FloatArray? {
        val e = rms(frame)
        recent[recentCount++ % recent.size] = e
        // Speech always has quiet gaps between syllables. If even the quietest frame of the
        // last second would count as speech, that level is background noise (a road, an
        // office), e.g. noise that was already loud when listening started.
        val have = minOf(recentCount, recent.size)
        if (have >= 10) { // from 200 ms on, so loud noise at the very start is learnt at once
            var quietest = Double.MAX_VALUE
            for (k in 0 until have) if (recent[k] < quietest) quietest = recent[k]
            if (quietest > noiseFloor * speechRatio) noiseFloor = quietest
        }
        val speech = e > max(noiseFloor * speechRatio, MIN_SPEECH_RMS)
        // Background level follows the quiet frames: falls quickly to them, rises slowly.
        noiseFloor = if (e < noiseFloor) noiseFloor * 0.8 + e * 0.2 else noiseFloor * NOISE_RISE
        if (speech) {
            inSpeech = true
            speechFrames++
            silenceFrames = 0
            segment += frame
        } else if (inSpeech) {
            silenceFrames++
            segment += frame
            if (silenceFrames * frameMs >= endSilenceMs) return emit(force = false)
        }
        if (segment.size * frameMs >= maxSegmentMs) return emit(force = false, keepOverlap = true)
        return null
    }

    @Suppress("UNUSED_PARAMETER")
    private fun emit(force: Boolean, keepOverlap: Boolean = false): FloatArray? {
        val enoughSpeech = speechFrames * frameMs >= minSpeechMs
        val result = if (segment.isNotEmpty() && enoughSpeech) toFloats() else null
        val keep = if (keepOverlap) segment.takeLast(overlapMs / frameMs) else emptyList()
        segment.clear()
        segment.addAll(keep)
        speechFrames = 0
        silenceFrames = 0
        lastPartialMs = 0
        inSpeech = keepOverlap && keep.isNotEmpty()
        return result
    }

    private fun toFloats(): FloatArray {
        val f = FloatArray(segment.sumOf { it.size })
        var p = 0
        for (fr in segment) for (s in fr) f[p++] = s / 32768f
        return f
    }

    private fun rms(frame: ShortArray): Double {
        var sum = 0.0
        for (s in frame) sum += s.toDouble() * s
        return sqrt(sum / frame.size)
    }

    private companion object {
        /** Below this RMS (≈ -50 dBFS) nothing is treated as speech, whatever the noise floor. */
        const val MIN_SPEECH_RMS = 100.0
        /** Per 20 ms frame: ×1.1 per second. */
        const val NOISE_RISE = 1.0019
    }
}

package com.scamsense.core.live

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Evens out the loudness of an utterance before speech-to-text. Call audio arrives at very
 * different levels (quiet handsets, far-away speakers, phone AGC); speech models trained on
 * normal recordings misread quiet audio, so it is brought to a steady level. DC offset is
 * removed first. Loud audio is never amplified past [maxPeak] (no clipping).
 */
object AudioLevel {
    const val TARGET_RMS = 0.08f
    const val MAX_GAIN = 12f
    const val MAX_PEAK = 0.97f

    /** Returns a new, normalised copy of [pcm] (float samples in [-1, 1]). */
    fun normalize(pcm: FloatArray, targetRms: Float = TARGET_RMS, maxGain: Float = MAX_GAIN, maxPeak: Float = MAX_PEAK): FloatArray {
        if (pcm.isEmpty()) return pcm
        var mean = 0.0
        for (s in pcm) mean += s
        mean /= pcm.size
        var sq = 0.0
        var peak = 0f
        for (s in pcm) {
            val v = (s - mean).toFloat()
            sq += v * v
            if (abs(v) > peak) peak = abs(v)
        }
        val rms = sqrt(sq / pcm.size).toFloat()
        if (rms < 1e-5f || peak < 1e-5f) return pcm.copyOf()
        val gain = minOf(targetRms / rms, maxGain, maxPeak / peak)
        return FloatArray(pcm.size) { i -> ((pcm[i] - mean) * gain).toFloat() }
    }

    fun rms(pcm: FloatArray): Float {
        if (pcm.isEmpty()) return 0f
        var sq = 0.0
        for (s in pcm) sq += s * s
        return sqrt(sq / pcm.size).toFloat()
    }
}

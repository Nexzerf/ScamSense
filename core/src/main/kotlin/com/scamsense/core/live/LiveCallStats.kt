package com.scamsense.core.live

import java.util.concurrent.atomic.AtomicInteger

/**
 * Timing of one listened call, for the diagnostics log: how long speech-to-text took, how far
 * behind the caller it ran, and when the first caution / warning came. This lets a slow phone
 * or a slow model be seen in a real call. Holds numbers only, no words.
 */
class LiveCallStats(private val clock: () -> Long = System::currentTimeMillis) {

    private val start = clock()
    private val heard = AtomicInteger()
    private var decodes = 0
    private var utterances = 0
    private var partials = 0
    private var sttTotal = 0L
    private var sttMax = 0L
    private var lagTotal = 0L
    private var lagMax = 0L
    private var firstCaution = -1L
    private var firstWarn = -1L

    /** An utterance was cut from the audio (capture thread). */
    fun heard() { heard.incrementAndGet() }

    /**
     * One decode of [count] finished utterances took [sttMs]; [lagMs] = from the end of the
     * oldest of them to the verdict, i.e. how long after the words were spoken they were checked.
     */
    fun decoded(count: Int, sttMs: Long, lagMs: Long) {
        decodes++
        utterances += count
        sttTotal += sttMs
        if (sttMs > sttMax) sttMax = sttMs
        lagTotal += lagMs
        if (lagMs > lagMax) lagMax = lagMs
    }

    fun partial() { partials++ }

    fun action(a: LiveCallMonitor.Action) {
        val t = clock() - start
        if (a != LiveCallMonitor.Action.NONE && firstCaution < 0) firstCaution = t
        if ((a == LiveCallMonitor.Action.WARN || a == LiveCallMonitor.Action.HANG_UP) && firstWarn < 0) firstWarn = t
    }

    /** Utterances cut from the audio but never checked (dropped, or the call ended first). */
    val missed: Int get() = (heard.get() - utterances).coerceAtLeast(0)

    fun summary(model: String): String {
        fun s(ms: Long) = if (ms < 0) "-" else "%.1fs".format(ms / 1000.0)
        val avg = if (decodes > 0) sttTotal / decodes else 0
        val lag = if (decodes > 0) lagTotal / decodes else 0
        return "call stats [$model]: ${s(clock() - start)} listened, utterances ${heard.get()} " +
            "(checked $utterances in $decodes decodes, missed $missed), partial looks $partials, " +
            "stt avg ${avg}ms max ${sttMax}ms, behind caller avg ${s(lag)} max ${s(lagMax)}, " +
            "first caution ${s(firstCaution)} first warning ${s(firstWarn)}"
    }

    companion object {
        /**
         * Joins utterances that queued while the recogniser was busy into one decode, with a short
         * pause between them. Whisper costs about the same for 3 s or 25 s of audio, so this
         * keeps a slow phone from falling behind (and dropping speech) at no extra cost.
         */
        fun join(parts: List<FloatArray>, gapSamples: Int): FloatArray {
            if (parts.size == 1) return parts[0]
            val out = FloatArray(parts.sumOf { it.size } + gapSamples * (parts.size - 1))
            var p = 0
            parts.forEachIndexed { i, part ->
                if (i > 0) p += gapSamples
                part.copyInto(out, p)
                p += part.size
            }
            return out
        }
    }
}

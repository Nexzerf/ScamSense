package com.scamsense.core.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AudioLevelTest {
    private fun tone(amp: Float, dc: Float = 0f, n: Int = 16_000) = FloatArray(n) { i -> dc + amp * sin(2 * PI * 300 * i / 16_000).toFloat() }

    @Test fun quietSpeechIsBroughtUpToTheTargetLevel() {
        val out = AudioLevel.normalize(tone(0.02f))
        assertEquals(AudioLevel.TARGET_RMS, AudioLevel.rms(out), 0.005f)
    }

    @Test fun veryQuietAudioIsBoostedAtMostMaxGain() {
        val inp = tone(0.001f)
        val out = AudioLevel.normalize(inp)
        assertEquals(AudioLevel.rms(inp) * AudioLevel.MAX_GAIN, AudioLevel.rms(out), 1e-4f)
    }

    @Test fun loudAudioNeverClips() {
        val out = AudioLevel.normalize(tone(0.99f))
        assertTrue(out.all { kotlin.math.abs(it) <= AudioLevel.MAX_PEAK + 1e-4f })
    }

    @Test fun dcOffsetIsRemoved() {
        val out = AudioLevel.normalize(tone(0.05f, dc = 0.2f))
        assertEquals(0f, out.average().toFloat(), 1e-3f)
    }

    @Test fun silenceIsLeftAlone() {
        val out = AudioLevel.normalize(FloatArray(800))
        assertTrue(out.all { it == 0f })
    }
}

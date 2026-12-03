package com.scamsense.core.live

import com.scamsense.core.live.LiveCallMonitor.Action
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCallStatsTest {

    @Test fun summaryShowsTimingAndMissedSpeech() {
        var now = 1_000L
        val s = LiveCallStats { now }
        repeat(3) { s.heard() }
        now += 4_000
        s.decoded(count = 2, sttMs = 300, lagMs = 900)
        s.action(Action.NONE)
        now += 2_000
        s.partial()
        s.action(Action.CAUTION)
        now += 3_000
        s.action(Action.WARN)
        assertEquals(1, s.missed)
        val text = s.summary("zipformer")
        assertTrue(text, text.contains("first caution 6.0s first warning 9.0s"))
        assertTrue(text, text.contains("missed 1"))
        assertTrue(text, text.contains("partial looks 1"))
    }

    @Test fun queuedUtterancesAreJoinedWithAPause() {
        val joined = LiveCallStats.join(listOf(floatArrayOf(1f, 2f), floatArrayOf(3f)), gapSamples = 2)
        assertArrayEquals(floatArrayOf(1f, 2f, 0f, 0f, 3f), joined, 0f)
        val one = floatArrayOf(5f)
        assertTrue(LiveCallStats.join(listOf(one), 2) === one)
    }
}

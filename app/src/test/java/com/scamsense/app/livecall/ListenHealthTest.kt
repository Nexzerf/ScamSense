package com.scamsense.app.livecall

import android.media.MediaRecorder
import com.scamsense.app.data.AppSettings
import com.scamsense.app.livecall.ListenHealth.Decision
import com.scamsense.app.livecall.ListenHealth.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenHealthTest {

    private val on = AppSettings(liveGuardEnabled = true)
    private val h = 60L * 60 * 1000

    @Test fun diagnosesWhatStopsListening() {
        assertNull(ListenHealth.diagnose(AppSettings(liveGuardEnabled = false), false, false, false))
        assertEquals(Problem.NOT_SET_UP, ListenHealth.diagnose(on, hasRoute = false, helperRunning = true, modelReady = true))
        assertEquals(Problem.NO_MODEL, ListenHealth.diagnose(on, hasRoute = true, helperRunning = true, modelReady = false))
        assertEquals(Problem.HELPER_DOWN, ListenHealth.diagnose(on, hasRoute = true, helperRunning = false, modelReady = true))
        assertNull(ListenHealth.diagnose(on, hasRoute = true, helperRunning = true, modelReady = true))
        assertNull(ListenHealth.diagnose(on, hasRoute = true, helperRunning = null, modelReady = true)) // Android 10: no helper
    }

    @Test fun caregiverIsToldOnlyWhenTheProblemLasts() {
        val t0 = 1_000_000_000L
        // First check that sees it: just start the clock.
        assertEquals(Decision.None, ListenHealth.decide(Problem.HELPER_DOWN, t0, brokenSince = 0, checks = 0, alerted = false))
        // Seen again an hour later (e.g. the phone just rebooted without Wi-Fi): still waiting.
        assertEquals(Decision.None, ListenHealth.decide(Problem.HELPER_DOWN, t0 + h, t0, 1, false))
        // Still broken 12 hours later: alert, once.
        assertEquals(Decision.Alert(Problem.HELPER_DOWN), ListenHealth.decide(Problem.HELPER_DOWN, t0 + 12 * h, t0, 1, false))
        assertEquals(Decision.None, ListenHealth.decide(Problem.HELPER_DOWN, t0 + 24 * h, t0, 2, true))
        // Fixed: say so, but only if the caregiver was told it was broken.
        assertEquals(Decision.Recovered, ListenHealth.decide(null, t0 + 30 * h, t0, 3, true))
        assertEquals(Decision.None, ListenHealth.decide(null, t0 + 30 * h, t0, 1, false))
    }

    @Test fun smsSaysWhatToDo() {
        val text = ListenHealth.alertText(Problem.HELPER_DOWN)
        assertTrue(text.startsWith("OnTumMai"))
        assertTrue(text.contains("หยุดทำงาน"))
        assertTrue(text.length < 300)
    }

    @Test fun switchesToVoiceCallOnlyOnDigitalSilence() {
        val down = MediaRecorder.AudioSource.VOICE_DOWNLINK
        assertTrue(LiveCallService.shouldSwitchSource(down, peak = 0))
        // A working line carries some noise even while the caller is quiet: keep the downlink.
        assertFalse(LiveCallService.shouldSwitchSource(down, peak = 40))
        assertFalse(LiveCallService.shouldSwitchSource(MediaRecorder.AudioSource.VOICE_CALL, peak = 0))
    }
}

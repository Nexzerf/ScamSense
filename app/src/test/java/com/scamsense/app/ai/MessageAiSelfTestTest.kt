package com.scamsense.app.ai

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Settings "test" button must always end with a clear answer, never stay "not loaded"
 * (v1.31 showed "AI ยังไม่พร้อม" when the model had in fact been preloaded fine).
 * The JVM has no ARM runtime, so here it must say the phone is not supported.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MessageAiSelfTestTest {
    @Test fun selfTestAlwaysGivesAReason() {
        val st = MessageAi.selfTest(ApplicationProvider.getApplicationContext())
        assertTrue(st is MessageAi.Status.Failed)
        assertEquals("เครื่องนี้ไม่รองรับ", (st as MessageAi.Status.Failed).reason)
        assertEquals(st, MessageAi.status.value)
    }
}

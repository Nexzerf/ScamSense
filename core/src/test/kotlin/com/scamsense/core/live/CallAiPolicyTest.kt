package com.scamsense.core.live

import com.scamsense.core.ai.MessageModel
import com.scamsense.core.engine.ScamAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the call-conversation AI may do on its own: a gentle caution, never a warning or hang-up. */
class CallAiPolicyTest {

    private fun model(call: Float) = object : MessageModel {
        override fun scamProbability(text: String): Float? = null
        override fun callScamProbability(window: String): Float? = call
    }

    private val calm = listOf("สวัสดีครับ", "วันนี้อากาศดีนะครับ", "แล้วเจอกันพรุ่งนี้ครับ")

    private fun actions(p: Float, partial: Boolean = false): List<LiveCallMonitor.Action> {
        val m = LiveCallMonitor(analyzer = ScamAnalyzer(messageModel = { model(p) }), autoHangUp = true)
        return calm.map { if (partial) m.onPartial(it).action else m.onTranscript(it).action }
    }

    @Test fun sureAiAloneOnlyCautions() {
        assertEquals(LiveCallMonitor.Action.CAUTION, actions(0.99f).first())
        assertEquals(listOf(LiveCallMonitor.Action.CAUTION, LiveCallMonitor.Action.NONE, LiveCallMonitor.Action.NONE), actions(0.99f))
    }

    @Test fun belowThresholdDoesNothing() {
        assertEquals(List(3) { LiveCallMonitor.Action.NONE }, actions(ScamAnalyzer.CALL_AI_THRESHOLD - 0.01f))
    }

    @Test fun partialLinesDoNotAskTheCallAi() {
        assertEquals(List(3) { LiveCallMonitor.Action.NONE }, actions(0.99f, partial = true))
    }
}

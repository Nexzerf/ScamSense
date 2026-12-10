package com.scamsense.core.live

import com.scamsense.core.ai.MessageModel
import com.scamsense.core.engine.ScamAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What the call-conversation AI may do on its own: a gentle caution, never a warning or hang-up.
 * When it is nearly sure a call is normal, it may hold back a rules-only hang-up (the warning stays).
 */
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

    /** Police script without block words: two DANGEROUS lines in a row hang up on rules alone. */
    private val police = listOf(
        "ผมโทรจากสถานีตำรวจครับ บัญชีของคุณพัวพันคดีฟอกเงิน",
        "ห้ามวางสาย ห้ามบอกใคร ต้องทำตามที่เจ้าหน้าที่บอก",
    )

    private fun top(lines: List<String>, p: Float?): LiveCallMonitor.Action {
        val analyzer = ScamAnalyzer(messageModel = { if (p == null) null else model(p) })
        val m = LiveCallMonitor(analyzer = analyzer)
        return lines.map { m.onTranscript(it).action }.maxBy { it.ordinal }
    }

    @Test fun aiNearlySureItIsNormalTurnsARulesHangUpIntoAWarning() {
        assertEquals(LiveCallMonitor.Action.HANG_UP, top(police, null))
        assertEquals(LiveCallMonitor.Action.WARN, top(police, LiveCallMonitor.AI_HANG_UP_VETO / 2))
        assertEquals(LiveCallMonitor.Action.HANG_UP, top(police, LiveCallMonitor.AI_HANG_UP_VETO))
        assertEquals(LiveCallMonitor.Action.HANG_UP, top(police, 0.5f))
    }

    @Test fun aVeryHighScoreIsAlsoHeldBack() {
        val line = listOf("ฝ่ายความปลอดภัยธนาคารแจ้งว่าบัญชีคุณจะถูกระงับภายในวันนี้ ขอเลขบัตรประชาชนและเลขบัญชีด่วน ถ้าคุณวางสายบัญชีจะถูกปิด")
        assertEquals(LiveCallMonitor.Action.HANG_UP, top(line, null))
        assertEquals(LiveCallMonitor.Action.WARN, top(line, 0f))
    }

    @Test fun blockLevelPatternsHangUpWhateverTheAiSays() {
        val safeAccount = listOf(
            "สวัสดีครับ ผมโทรจากสถานีตำรวจนครบาล",
            "ตอนนี้บัญชีของคุณพัวพันกับคดีฟอกเงิน",
            "คุณต้องโอนเงินทั้งหมดไปที่บัญชีปลอดภัยเพื่อตรวจสอบ ห้ามวางสาย",
        )
        assertEquals(LiveCallMonitor.Action.HANG_UP, top(safeAccount, 0f))
    }

    @Test fun theVetoCanBeTurnedOff() {
        val m = LiveCallMonitor(analyzer = ScamAnalyzer(messageModel = { model(0f) }), aiHangUpVeto = null)
        assertEquals(LiveCallMonitor.Action.HANG_UP, police.map { m.onTranscript(it).action }.maxBy { it.ordinal })
    }

    @Test fun partialLinesDoNotAskTheCallAi() {
        assertEquals(List(3) { LiveCallMonitor.Action.NONE }, actions(0.99f, partial = true))
    }
}

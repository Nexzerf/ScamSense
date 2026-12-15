package com.scamsense.core.engine

import com.scamsense.core.ai.MessageModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An SMS model that is all but sure a message is ordinary keeps weak rule signals from warning. */
class AiGenuineVetoTest {

    private fun result(a: ScamAnalyzer, text: String) = (a.analyze(CheckType.MESSAGE, text) as AnalysisOutcome.Success).result

    private fun model(p: Float) = object : MessageModel {
        override fun scamProbability(text: String) = p
    }

    // A genuine "your password was changed" notice: the rules alone make it suspicious.
    private val notice = "บัญชีของคุณมีการเปลี่ยนรหัสผ่านเรียบร้อยแล้ว หากไม่ใช่คุณโปรดติดต่อ Call Center"

    @Test fun weakRuleSignalsAloneStillWarn() {
        assertEquals(RiskLevel.SUSPICIOUS, result(ScamAnalyzer(), notice).level)
    }

    @Test fun aVerySureGenuineScoreLowersAWeakWarning() {
        val r = result(ScamAnalyzer(messageModel = { model(0.001f) }), notice)
        assertEquals(RiskLevel.SAFE, r.level)
        assertTrue(r.signals.any { it.title == ScamAnalyzer.AI_GENUINE_TITLE })
    }

    @Test fun aLessSureScoreDoesNot() {
        assertEquals(RiskLevel.SUSPICIOUS, result(ScamAnalyzer(messageModel = { model(0.01f) }), notice).level)
    }

    @Test fun aDangerousRuleScoreStands() {
        val text = "บัญชีของท่านถูกระงับ กรุณายืนยันตัวตนและแจ้งรหัส OTP ภายใน 24 ชม. ที่ bit.ly/3abcd มิฉะนั้นจะถูกดำเนินคดี"
        assertEquals(RiskLevel.DANGEROUS, result(ScamAnalyzer(), text).level)
        assertEquals(RiskLevel.DANGEROUS, result(ScamAnalyzer(messageModel = { model(0.001f) }), text).level)
    }
}

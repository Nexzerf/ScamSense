package com.scamsense.core.ai

import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.ScamAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules OR model: how a model score changes the verdict (fake model, no download needed). */
class MessageModelAnalyzerTest {

    private val plain = "โปรห้ามพลาด กดเลย p48q.com/fop"

    private fun check(p: Float?, text: String = plain, type: CheckType = CheckType.MESSAGE, speech: Boolean = false): RiskResult {
        var asked = 0
        val a = ScamAnalyzer(messageModel = { MessageModel { asked++; p } })
        return ((a.analyze(type, text, speech = speech) as AnalysisOutcome.Success).result).also {
            if (type != CheckType.MESSAGE || speech) assertEquals("model must not be asked", 0, asked)
        }
    }

    @Test fun rulesAloneLetThisThrough() {
        assertEquals(RiskLevel.SAFE, check(null).level)
    }

    @Test fun modelLiftsAMissedScamToSuspicious() {
        val r = check(0.6f)
        assertEquals(RiskLevel.SUSPICIOUS, r.level)
        assertTrue(r.signals.any { it.title == ScamAnalyzer.AI_TITLE && "ปานกลาง" in it.detail })
    }

    @Test fun highConfidenceSaysSo() {
        assertTrue(check(0.97f).signals.first { it.title == ScamAnalyzer.AI_TITLE }.detail.contains("สูง"))
    }

    @Test fun lowScoreChangesNothing() {
        val r = check(0.1f)
        assertEquals(RiskLevel.SAFE, r.level)
        assertFalse(r.signals.any { it.title == ScamAnalyzer.AI_TITLE })
    }

    @Test fun lowScoreNeverClearsWhatRulesFound() {
        val scam = "บัญชีของคุณถูกระงับ กรุณากรอกรหัส OTP ที่ https://scb-verify.xyz ด่วน"
        assertEquals(check(null, scam).level, check(0.0f, scam).level)
    }

    @Test fun notUsedForCallsOrLinks() {
        assertFalse(check(0.99f, type = CheckType.LINK).signals.any { it.title == ScamAnalyzer.AI_TITLE })
        assertFalse(check(0.99f, "สวัสดีครับ ผมโทรจากธนาคาร", speech = true).signals.any { it.title == ScamAnalyzer.AI_TITLE })
    }

    @Test fun aBrokenModelFallsBackToRules() {
        val a = ScamAnalyzer(messageModel = { MessageModel { error("native crash") } })
        assertEquals(RiskLevel.SAFE, (a.analyze(CheckType.MESSAGE, plain) as AnalysisOutcome.Success).result.level)
    }

    @Test fun softmax() {
        assertEquals(0.5f, OnnxMessageModel.softmaxScam(floatArrayOf(1f, 1f)), 1e-6f)
        assertTrue(OnnxMessageModel.softmaxScam(floatArrayOf(-3f, 4f)) > 0.99f)
    }
}

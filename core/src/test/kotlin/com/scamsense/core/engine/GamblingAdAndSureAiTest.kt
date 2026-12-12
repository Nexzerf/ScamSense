package com.scamsense.core.engine

import com.scamsense.core.ai.MessageModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gambling ads that avoid the usual words, and a very sure AI counting like a strong rule. */
class GamblingAdAndSureAiTest {

    private val ad = "👑 เลือกเล่นเวบใหญ่ 🧧 เฮงทั้งวัน ปังทั้งเดือน ✨ cutt.ly/cyJhMiPN"

    private fun result(a: ScamAnalyzer, text: String) = (a.analyze(CheckType.MESSAGE, text) as AnalysisOutcome.Success).result

    private fun model(p: Float) = object : MessageModel {
        override fun scamProbability(text: String) = p
    }

    @Test fun gamblingAdWordsAreFoundByTheRules() {
        assertTrue(result(ScamAnalyzer(), ad).signals.any { it.title == "ชวนเล่นพนันออนไลน์" })
        assertTrue(result(ScamAnalyzer(), "7-xb สายบ๊าเลือกโต๊ะได้หลายแบบ จ่ายxนัก ฝ-ถ ทันใจ https://xct.ad/yfSJeg").signals.any { it.title == "ชวนเล่นพนันออนไลน์" })
        assertTrue(result(ScamAnalyzer(), "ฟรีเครดิต ทดลองเล่น คลิก http://lin.ee/x เว็บใหญ่ถอนไว").signals.any { it.title == "ชวนเล่นพนันออนไลน์" })
    }

    @Test fun aVerySureAiMakesALinkWithAGamblingWordDangerous() {
        assertEquals(RiskLevel.DANGEROUS, result(ScamAnalyzer(messageModel = { model(0.99f) }), ad).level)
    }

    @Test fun aLessSureAiKeepsTheSmallWeight() {
        val text = "โปรเดือนนี้ ห้ามพลาด กดเลย p48q.com/fop"
        fun aiWeight(p: Float) = result(ScamAnalyzer(messageModel = { model(p) }), text).signals.single { it.title == ScamAnalyzer.AI_TITLE }.weight
        assertEquals(ScamAnalyzer.AI_STRONG_WEIGHT, aiWeight(0.99f))
        assertEquals(ScamAnalyzer.AI_WEIGHT, aiWeight(0.5f))
    }
}

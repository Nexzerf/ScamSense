package com.scamsense.core.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallCaptionTest {

    @Test fun keepsTheLastLinesAndClearsTheSentenceInProgress() {
        val c = CallCaption(keepLines = 2)
        c.onPartial("สวัสดีครับ ผมโทรจาก")
        assertEquals("สวัสดีครับ ผมโทรจาก", c.partial)
        c.onLine("สวัสดีครับ ผมโทรจากสถานีตำรวจ")
        c.onLine("บัญชีของคุณพัวพันคดี")
        c.onLine("ต้องโอนเงินไปตรวจสอบ")
        assertEquals(listOf("บัญชีของคุณพัวพันคดี", "ต้องโอนเงินไปตรวจสอบ"), c.shown)
        assertEquals("", c.partial)
    }

    @Test fun masksLongNumbersAndDropsNoise() {
        val c = CallCaption()
        c.onLine("โอนเข้าบัญชี 1234567890 นะครับ")
        assertFalse(c.shown.single().contains("1234567"))
        assertTrue(c.shown.single().contains("890"))
        c.onLine("[เพลง]")
        assertEquals(1, c.shown.size)
    }

    @Test fun cutsAVeryLongLineFromTheFront() {
        val c = CallCaption(maxChars = 20)
        c.onLine("ก".repeat(30) + "ปลายประโยค")
        assertTrue(c.shown.single().startsWith("…"))
        assertTrue(c.shown.single().endsWith("ปลายประโยค"))
    }

    @Test fun findsRiskyWordsAndMergesNeighbours() {
        val text = "ให้โอนเงินเข้าบัญชีปลอดภัย แล้วบอก OTP"
        val words = CallCaption.riskyRanges(text).map { text.substring(it.first, it.last + 1) }
        assertEquals(listOf("โอน", "บัญชีปลอดภัย", "OTP"), words)
        assertTrue(CallCaption.riskyRanges("สวัสดีค่ะ ไปกินข้าวกัน").isEmpty())
    }
}

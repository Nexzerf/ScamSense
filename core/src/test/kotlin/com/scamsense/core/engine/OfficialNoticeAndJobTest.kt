package com.scamsense.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Agency warnings and pay-in notices are not scams; "task" job offers sold by daily pay are. */
class OfficialNoticeAndJobTest {

    private val analyzer = ScamAnalyzer()
    private fun result(text: String) = (analyzer.analyze(CheckType.MESSAGE, text) as AnalysisOutcome.Success).result
    private fun level(text: String) = result(text).level

    @Test fun agencyWarningsWithoutAChannelAreSafe() {
        listOf(
            "ธนาคารแห่งประเทศไทย เตือนภัย ธนาคารไม่มีนโยบายส่งลิงก์ให้ลูกค้ายืนยันตัวตนหรือรับเงินคืน",
            "ตำรวจไซเบอร์ขอเตือน อย่าหลงเชื่อคนแปลกหน้าที่ให้ติดตั้งแอปหรือโอนเงินไปบัญชีปลอดภัย",
            "สำนักงาน กสทช. เตือนภัย ไม่มีนโยบายโทรขู่ระงับเบอร์ หากสงสัยโทรสายด่วน 1200",
        ).forEach { assertEquals(it, RiskLevel.SAFE, level(it)) }
    }

    @Test fun warningWordsDoNotCoverALinkALineOrAnAccountNumber() {
        listOf(
            "เตือนภัย บัญชีของคุณถูกระงับ ยืนยันตัวตนที่ https://secure-verify.co/kb",
            "เตือนภัย บัญชีของคุณมีความเสี่ยง แอดไลน์ @safe-bank ด่วน เพื่อย้ายเงิน",
            "ขอเตือน บัญชีของท่านถูกอายัด โอนเงินไปบัญชีปลอดภัย 123-4-56789-0 ทันที",
        ).forEach { text ->
            assertTrue(text, result(text).signals.none { it.title == "ดูเหมือนข้อความเตือนภัยจากหน่วยงาน" })
        }
        assertNotEquals(RiskLevel.SAFE, level("เตือนภัย บัญชีของคุณถูกระงับ ยืนยันตัวตนที่ https://secure-verify.co/kb"))
    }

    @Test fun payInNoticesAreNotWarnings() {
        listOf(
            "กรมบัญชีกลางโอนเงินเบี้ยยังชีพเข้าบัญชีธนาคารของท่านแล้ว 600 บาท ตรวจสอบได้ที่สมุดบัญชี",
            "สหกรณ์ออมทรัพย์แจ้งโอนเงินปันผลประจำปีเข้าบัญชีสมาชิกวันที่ 20 นี้",
        ).forEach { assertEquals(it, RiskLevel.SAFE, level(it)) }
        // Asking for a fee or a code, or giving a link, is scored as usual.
        listOf(
            "กรมบัญชีกลางโอนเงินเข้าบัญชีธนาคารของท่านไม่สำเร็จ กรุณาชำระค่าธรรมเนียม 200 บาทที่ https://cgd-refund.co/x",
            "เงินชดเชยจะโอนเข้าบัญชีของท่าน กรุณาแจ้งรหัส OTP ให้เจ้าหน้าที่",
        ).forEach { assertNotEquals(it, RiskLevel.SAFE, level(it)) }
    }

    @Test fun deliveryTimeIsNotADeadline() {
        assertEquals(RiskLevel.SAFE, level("พัสดุ TH1234567890A จะนำจ่ายถึงผู้รับภายในวันนี้ บุรุษไปรษณีย์จะโทรก่อนเข้าส่ง"))
    }

    @Test fun balanceStatementIsNotAnAssetQuestion() {
        assertEquals(RiskLevel.SAFE, level("ยอดเงินคงเหลือในระบบเติมเงินของท่านต่ำกว่า 10 บาท เติมได้ที่ร้านสะดวกซื้อ"))
    }

    @Test fun codeSentToYouWithABareDomainOrOfficialLinkIsAnOtpNotice() {
        assertEquals(RiskLevel.SAFE, level("482913 คือรหัสยืนยันของคุณสำหรับ example.com"))
        assertNotEquals(RiskLevel.SAFE, level("กรุณาแจ้งรหัส OTP 482913 ที่ https://verify-acc.co/login"))
    }

    @Test fun taskJobsSoldByDailyPayAreFlagged() {
        listOf(
            "รับสมัครงานพาร์ทไทม์ ทำผ่านมือถือ รายได้วันละ 1,500 บาท สนใจแอดไลน์ @job88",
            "งาน part-time กดยอดไลค์ให้ร้านค้า จ่ายเงินรายวัน 800 บาท/วัน ติดต่อ line: hr2024",
        ).forEach { assertNotEquals(it, RiskLevel.SAFE, level(it)) }
        assertTrue(result("งานภารกิจออนไลน์ วันละ 2000 ทำที่บ้านได้").signals.any { it.title == "ชวนทำงานโดยอ้างรายได้ต่อวันสูง" })
    }
}

package com.scamsense.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisguiseAndPremiumTest {

    private val analyzer = ScamAnalyzer()
    private fun result(text: String) = (analyzer.analyze(CheckType.MESSAGE, text) as AnalysisOutcome.Success).result
    private fun titles(text: String) = result(text).signals.filter { it.weight > 0 }.map { it.title }

    @Test fun disguisedSpellingsAreUndoneForMatching() {
        fun c(s: String) = TextNormalizer.compact(TextNormalizer.normalize(s))
        assertEquals(c("สิ้นเดือน"), c("สิ้uเดือu"))
        assertEquals(c("แตกง่าย"), c("แ̤ต̤ก̤ง่าย"))
        assertEquals(c("แตกง่าย"), c("เ̲เ̲ต̲ก̲ง่̲า̲ย̲"))
        assertEquals(c("แจกฟรี"), c("llจกฟรี"))
        assertEquals(c("ซื้อฟรี"), c("ซื้oฟsี"))
        assertEquals(c("ถอนได้"), c("ถoนได้"))
        assertEquals(c("คูณ10เท่า"), c("คูณ10เท่ๅ"))
        assertEquals(c("สาวถ้ำ"), c("สาวถํ้า"))
        // Real Latin words are kept.
        assertEquals("ส่งsmsให้", c("ส่ง sms ให้"))
        assertEquals("ดูmvใหม่", c("ดู MV ใหม่"))
    }

    @Test fun disguiseDetectorIgnoresOrdinaryMixedText() {
        listOf("สิ้uเดือu", "แ̤ต̤ก̤ง่าย", "llจกฟรี 100", "คูณ10เท่ๅ").forEach { assertTrue(it, TextNormalizer.hasDisguisedThai(it)) }
        listOf(
            "ส่ง sms ให้แม่ด้วย", "ดู MV ใหม่ได้แล้ว", "รหัส OTP ของคุณคือ 123456 (Ref: AB12)", "ฤๅษี",
            "แอดไลน์ @shopabc ลด 50%", "โปร iPhone ราคาพิเศษ", "ห้อง B ชั้น 5", "ราคาx2 ส่งฟรี", "เสื้อไซซ์ M สีดำ",
        ).forEach { assertFalse(it, TextNormalizer.hasDisguisedThai(it)) }
    }

    @Test fun premiumSubscriptionIsFlaggedWithCancelAdvice() {
        val r = result("ลุ้นรวยเปรี้ยงทองแสนทุกเดือน กดเลย *168# สมัครข่าวเด่น 3บ/ขค")
        assertTrue(r.level != RiskLevel.SAFE)
        assertTrue(ScamAnalyzer.PREMIUM_TITLE in r.signals.map { it.title })
        assertTrue(r.advice.any { "*137" in it })
        assertTrue(ScamAnalyzer.PREMIUM_TITLE in titles("สมัครรับเลขมงคล กด *480*641# (3บ.SMS)"))
        assertTrue(ScamAnalyzer.PREMIUM_TITLE in titles("เช็กดวงกด *298*77# (10บ/วัน)"))
    }

    @Test fun operatorCodesAreNotPremiumSpam() {
        listOf(
            "ตรวจสอบยอดเงินคงเหลือ กด *121# โทรออก (ฟรี)",
            "คุณได้รับสิทธิโทรไม่อั้นในเครือข่ายนาน 1 ปี ตรวจสอบระยะเวลารับสิทธิกด *510*60#โทรออก (ฟรี)",
            "เน็ตไม่อั้น 1 วัน 19บ./วัน สมัครกด *777*1# โทรออก",
            "คุณมีสิทธิยืมเงินจากทรู ไปใช้โทร/เล่นเน็ต แล้วค่อยเติมเงินคืน กด *827#",
        ).forEach { assertFalse(it, ScamAnalyzer.PREMIUM_TITLE in titles(it)) }
    }

    @Test fun disguisedGamblingSpamIsCaught() {
        val r = result("🎉 สิ้uเดือu สาว̲ถ้ำ̲ ทุu19 ซื้oฟsี คูณ10เท่ๅ llตก̲60,000 w-zo.com/vd1")
        assertEquals(RiskLevel.DANGEROUS, r.level)
        assertTrue(ScamAnalyzer.DISGUISE_TITLE in r.signals.map { it.title })
    }

    @Test fun commonMisspellingsAndGluedLinksAreRead() {
        fun c(s: String) = TextNormalizer.compact(TextNormalizer.normalize(s))
        assertEquals(c("คลิกลิงก์"), c("คลิ๊กลิงค์"))
        assertEquals("cutt.ly", UrlAnalyzer.extract("ยื่นกู้ คลิ๊ก:cutt.ly/yCsWIsC").single().host)
        assertEquals("sjkfekr99.com", UrlAnalyzer.extract("คุณได้รับ หนึ่งพัน th.Bhttp://sjkfekr99.com/i/W").single().host)
        assertEquals("bit.ly", UrlAnalyzer.extract("ฟรี100 👉bit.ly/3I7VYjM").single().host)
    }

    @Test fun loanFreeMoneyAndDepositBonusBaitIsFlagged() {
        listOf(
            "【KTB】ให้สิทธิ์คุณยื่นสินเชื่อกู้ คลิ๊ก:cutt.ly/yCsWIsC",
            "คุณสามารถกู้ 230,000 บาทจากทางเรา คลิ๊ก:line.me/ti/p/6ng785zcEw",
            "ทุกวันได้รับ 6,000 THB คลิก https://line.me/ti/p/f4iSgP8NVL",
            "สมาชิกใหม่ฝาก100รับ200แนะนำเพื่อน https://lin.ee/zFEK1FH",
            "❗ฟรี100 ไม่ต้องแชร์❗ วันนี้เท่านั้น 👉 bit.ly/3I7VYjM",
            "ลุ้นทองคำหนัก 1บาท.กด5909# สมัครดวงรวย 3บ/sms",
            "ลุ้นรับค่าโทรฟรี!1,000บ. กด *498*4# โทรออก สมัครรหัสรวยโชคปัง(10บ/วัน)",
        ).forEach { assertTrue(it, result(it).level != RiskLevel.SAFE) }
    }

    @Test fun ordinaryMoneyMessagesAreNotFreeMoneyBait() {
        listOf(
            "คุณได้รับเงิน 1,500 บาท จาก นาย ก เข้าบัญชี x1234",
            "ได้รับสินค้าแล้วรีวิวได้ที่แอป",
        ).forEach { assertFalse(it, ScamAnalyzer.FREE_MONEY_TITLE in titles(it)) }
    }
}

class GamblingTermBoundaryTest {
    @Test fun leftWithTheGuardIsNotGambling() {
        val r = (ScamAnalyzer().analyze(CheckType.MESSAGE, "ไปรษณีย์มาส่งของไม่เจอคน ฝากไว้ที่ป้อมยามนะคะ") as AnalysisOutcome.Success).result
        assertEquals(RiskLevel.SAFE, r.level)
    }
}

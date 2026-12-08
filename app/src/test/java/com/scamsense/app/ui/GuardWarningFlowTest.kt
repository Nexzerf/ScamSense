package com.scamsense.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.scamsense.app.guard.LinkGuardPolicy.Verdict
import com.scamsense.app.ui.alert.LinkWarningContent
import com.scamsense.app.ui.alert.MessageWarningActivity.Mode
import com.scamsense.app.ui.alert.MessageWarningContent
import com.scamsense.app.ui.theme.ScamSenseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The full-screen scam-message and risky-link warnings: safe button works, "continue anyway" waits. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class GuardWarningFlowTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { ScamSenseTheme(darkTheme = true) { Box(Modifier.fillMaxSize()) { content() } } }
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
    }

    private fun tick(seconds: Int) {
        repeat(seconds) { compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle() }
    }

    @Test fun dangerousLinkMustWaitTenSecondsBeforeOpening() {
        var closed = 0; var opened = 0
        show {
            LinkWarningContent("kerry-th-express.com", Verdict.BLOCK, listOf("ชื่อเว็บเลียนแบบบริษัทขนส่ง"), "KERRY",
                "ลูกสาว สมใจ", "0812345678", { closed++ }, {}, {}, { opened++ })
        }
        compose.onNodeWithText("หยุด! ลิงก์นี้อันตราย").assertIsDisplayed()
        compose.onNodeWithText("เว็บ kerry-th-express.com").assertIsDisplayed()
        compose.onNodeWithText("โทรถาม ลูกสาว สมใจ").assertIsDisplayed()
        compose.onNodeWithText("เปิดต่อ ฉันเข้าใจความเสี่ยง (10)").assertIsNotEnabled()
        tick(5)
        compose.onNodeWithText("เปิดต่อ ฉันเข้าใจความเสี่ยง (5)").assertIsNotEnabled()
        tick(5)
        compose.onNodeWithText("เปิดต่อ ฉันเข้าใจความเสี่ยง").assertIsEnabled().performClick()
        assertEquals(1, opened)
        compose.onNodeWithText("ไม่เปิดลิงก์นี้").performClick()
        assertEquals(1, closed)
    }

    @Test fun suspiciousLinkWaitsFiveSeconds() {
        show {
            LinkWarningContent("bit.ly", Verdict.WARN, emptyList(), null, "", "", {}, {}, {}, {})
        }
        compose.onNodeWithText("ลิงก์นี้น่าสงสัย").assertIsDisplayed()
        compose.onNodeWithText("เปิดต่อ (5)").assertIsNotEnabled()
        tick(5)
        compose.onNodeWithText("เปิดต่อ").assertIsEnabled()
    }

    @Test fun scamMessageWarningSaysTheNotificationWasHidden() {
        var safe = 0; var reasons = 0
        show {
            MessageWarningContent(Mode.MESSAGE, "TH-POST", "พัสดุตกค้าง", 0, true, "", "",
                { safe++ }, {}, {}, { reasons++ }, {})
        }
        compose.onNodeWithText("ข้อความหลอกลวง!").assertIsDisplayed()
        compose.onNodeWithText("ข้อความจาก TH-POST เข้าข่ายมิจฉาชีพ").assertIsDisplayed()
        compose.onNodeWithText("ซ่อนการแจ้งเตือนของข้อความนี้ให้แล้ว").assertIsDisplayed()
        compose.onNodeWithText("ดูว่าทำไมจึงอันตราย").performClick()
        compose.onNodeWithText("รับทราบ จะไม่ทำตาม").performClick()
        assertEquals(1, reasons); assertEquals(1, safe)
    }

    @Test fun scamMessageWarningBlocksTheSenderAfterConfirming() {
        var blocked = 0; var linkGuard = 0
        show {
            MessageWarningContent(Mode.MESSAGE, "ข้อความ · TH-POST", null, 0, true, "", "",
                {}, {}, {}, null, {}, sender = "TH-POST", onBlockSender = { blocked++ },
                linkGuardOff = true, onLinkGuard = { linkGuard++ })
        }
        compose.onNodeWithText("บล็อกผู้ส่งนี้").performScrollTo().performClick()
        tick(1)
        // A name, not a number: the dialog warns that real messages under that name are hidden too.
        compose.onNodeWithText("บล็อก TH-POST?").assertIsDisplayed()
        compose.onNodeWithText("บล็อก").performClick()
        tick(1)
        assertEquals(1, blocked)
        compose.onNodeWithText("เปิดการตรวจลิงก์").performScrollTo().performClick()
        assertEquals(1, linkGuard)
    }

    @Test fun blockedPhoneSenderOffersThePhonesOwnBlockList() {
        var system = 0
        show {
            MessageWarningContent(Mode.MESSAGE, "ข้อความ · 081-234-5678", null, 0, true, "", "",
                {}, {}, {}, null, {}, sender = "081-234-5678", senderBlocked = true, onSystemBlock = { system++ })
        }
        compose.onNodeWithText("บล็อก 081-234-5678 แล้ว ข้อความใหม่จากผู้ส่งนี้จะถูกซ่อนทุกครั้ง").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("บล็อก SMS ในเครื่องด้วย").performScrollTo().performClick()
        assertEquals(1, system)
    }

    @Test fun browserWarningSendsHomeAndLetsThemContinueOnlyAfterAPause() {
        var safe = 0; var didNotTap = 0
        show {
            MessageWarningContent(Mode.BROWSER, "", null, 3, false, "", "",
                { safe++ }, {}, {}, null, { didNotTap++ })
        }
        compose.onNodeWithText("ระวัง! อย่ากรอกข้อมูล").assertIsDisplayed()
        compose.onNodeWithText("คุณได้รับข้อความหลอกลวงจาก ผู้ส่งที่ไม่รู้จัก เมื่อ 3 นาทีที่แล้ว").assertIsDisplayed()
        compose.onNodeWithText("ไม่ได้กดลิงก์นั้น ใช้งานต่อ (5)").assertIsNotEnabled()
        tick(5)
        compose.onNodeWithText("ไม่ได้กดลิงก์นั้น ใช้งานต่อ").performClick()
        compose.onNodeWithText("ปิดหน้าเว็บ กลับหน้าหลัก").performClick()
        assertEquals(1, didNotTap); assertEquals(1, safe)
    }
}

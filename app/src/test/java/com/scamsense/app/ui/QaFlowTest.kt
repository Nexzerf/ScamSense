package com.scamsense.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.scamsense.app.data.AppSettings
import com.scamsense.app.ui.components.StepWizard
import com.scamsense.app.ui.components.WizardStep
import com.scamsense.app.ui.screens.HistoryScreen
import com.scamsense.app.ui.screens.HomeScreen
import com.scamsense.app.ui.screens.ResultScreen
import com.scamsense.app.ui.screens.SettingsScreen
import com.scamsense.app.ui.screens.TransactionScreen
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.ScamAnalyzer
import com.scamsense.core.engine.TransactionInput
import com.scamsense.core.engine.TransactionSituation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * QA pass: drives every interactive flow the way a user would (tap, type, go back) and
 * checks the callbacks and visible state, so no step silently does nothing.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class QaFlowTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val analyzer = ScamAnalyzer()
    private val caregiver = AppSettings(caregiverName = "ลูกสาว สมใจ", caregiverPhone = "0812345678")
    private val dangerMsg = "ติดต่อจากสถานีตำรวจ บัญชีของท่านพัวพันคดีฟอกเงิน ต้องโอนเงินไปบัญชีปลอดภัยเพื่อตรวจสอบ ห้ามวางสาย ห้ามบอกใคร"

    private fun result(type: CheckType, text: String): RiskResult =
        (analyzer.analyze(type, text) as AnalysisOutcome.Success).result

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            ScamSenseTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) { content() } }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    // ------------------------------------------------------------------ "I was scammed" guide

    @Test fun scamRecoveryGuideWalksThroughAllSteps() {
        var appScan = false
        var closed = false
        show {
            com.scamsense.app.ui.screens.ScamRecoveryWizard(caregiver, onClose = { closed = true }, onOpenAppScan = { appScan = true }, onSetupCaregiver = {})
        }
        val titles = listOf("หยุดคุยกับคนร้ายก่อน", "โทร 1441 ให้ระงับบัญชีคนร้าย", "โทรหาธนาคารของคุณ", "แจ้งความออนไลน์",
            "เก็บหลักฐานไว้", "บอกลูกสาว สมใจ", "ตรวจเครื่องและเปลี่ยนรหัส")
        titles.forEachIndexed { i, t ->
            compose.onNodeWithText(t).assertIsDisplayed()
            compose.onNodeWithText("ขั้นที่ ${i + 1} จาก ${titles.size}").assertIsDisplayed()
            if (t == "โทรหาธนาคารของคุณ") compose.onNodeWithText("02-888-8888").assertExists()
            if (i < titles.lastIndex) { compose.onNodeWithText("ถัดไป").performClick(); compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
        }
        compose.onNodeWithText("ตรวจแอปในเครื่อง").performClick()
        assertTrue(appScan)
        compose.onNodeWithText("เสร็จแล้ว").performClick()
        assertTrue(closed)
    }

    @Test fun scamRecoveryWithoutCaregiverOffersToAddOne() {
        var setup = false
        show { com.scamsense.app.ui.screens.ScamRecoveryWizard(AppSettings(), onClose = {}, onOpenAppScan = {}, onSetupCaregiver = { setup = true }) }
        repeat(5) { compose.onNodeWithText("ถัดไป").performClick(); compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
        compose.onNodeWithText("บอกลูกหลานหรือคนที่ไว้ใจ").assertIsDisplayed()
        compose.onNodeWithText("เพิ่มผู้ดูแล").performClick()
        assertTrue(setup)
    }

    @Test fun dangerousResultLinksToTheScamGuide() {
        var opened = false
        show {
            ResultScreen(result(CheckType.MESSAGE, dangerMsg), caregiver, {}, {}, {}, {}, {}, {}, {}, onScammed = { opened = true })
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("โอนเงินไปแล้ว? ทำตามขั้นตอนนี้"))
        compose.onNodeWithText("โอนเงินไปแล้ว? ทำตามขั้นตอนนี้").performClick()
        assertTrue(opened)
    }

    // ------------------------------------------------------------------ step wizard

    @Test fun wizardNextBackAndBlockedStep() {
        var finished = false
        var closed = false
        show {
            StepWizard(
                "ทดสอบ",
                listOf(
                    WizardStep(Icons.Rounded.Info, "ขั้นแรก", "ทำสิ่งนี้"),
                    WizardStep(Icons.Rounded.Info, "ขั้นรอ", "รอก่อน", canProceed = false, waitingLabel = "กำลังรอ"),
                    WizardStep(Icons.Rounded.Info, "ขั้นสุดท้าย", "จบ"),
                ),
                onClose = { closed = true },
                onFinish = { finished = true },
            )
        }
        compose.onNodeWithText("ขั้นที่ 1 จาก 3").assertIsDisplayed()
        compose.onNodeWithText("ถัดไป").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("ขั้นรอ").assertIsDisplayed()
        // A step that is not done yet must not let the user skip ahead.
        compose.onNodeWithText("กำลังรอ").assertIsNotEnabled()
        compose.onNodeWithText("ย้อนกลับ").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("ขั้นแรก").assertIsDisplayed()
        compose.onNodeWithContentDescription("ปิด").performClick()
        assertTrue(closed)
        assertFalse(finished)
    }

    @Test fun wizardFinishOnLastStep() {
        var finished = false
        show {
            StepWizard("ทดสอบ", listOf(WizardStep(Icons.Rounded.Info, "เดียว", "ข้อเดียว")), onClose = {}, onFinish = { finished = true })
        }
        compose.onNodeWithText("เสร็จแล้ว").assertIsEnabled().performClick()
        assertTrue(finished)
    }

    // ------------------------------------------------------------------ transaction pages

    @Test fun transactionWalksAllPagesAndSendsAnswers() {
        var sent: TransactionInput? = null
        show { TransactionScreen(analyzing = false, onAnalyze = { sent = it }, onBack = {}) }
        compose.onNodeWithText("ขั้นที่ 1 จาก 4").assertIsDisplayed()
        compose.onNodeWithText("จำนวนเงิน (บาท)").performTextInput("5000")
        compose.onNodeWithText("ถัดไป").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("ไม่รู้จัก").performClick()
        compose.onNodeWithText("ถัดไป").performClick()
        compose.mainClock.advanceTimeBy(800)
        val first = TransactionSituation.entries.first()
        compose.onNodeWithText(first.label).performClick()
        compose.onNodeWithText("เลือกแล้ว 1 ข้อ").assertIsDisplayed()
        compose.onNodeWithText("ถัดไป").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("ประเมินความเสี่ยง").performClick()
        val input = assertNotNullAndGet(sent)
        assertEquals(5000.0, input.amount!!, 0.001)
        assertFalse(input.knowsRecipientPersonally)
        assertEquals(setOf(first), input.situations)
    }

    @Test fun transactionBackKeepsAnswers() {
        show { TransactionScreen(analyzing = false, onAnalyze = {}, onBack = {}) }
        compose.onNodeWithText("ถัดไป").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("รู้จัก").performClick()
        compose.onNodeWithText("ย้อนกลับ").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("ขั้นที่ 1 จาก 4").assertIsDisplayed()
    }

    // ------------------------------------------------------------------ result actions

    @Test fun dangerResultShowsWarningAndActionsWork() {
        var hotline = 0; var share = 0; var notify = 0
        show {
            ResultScreen(result(CheckType.MESSAGE, dangerMsg), caregiver, {}, {}, { notify++ }, {}, { share++ }, { hotline++ }, {})
        }
        compose.onNodeWithText("หยุด! อย่าทำตามข้อความนี้").assertIsDisplayed()
        compose.onNodeWithText("แจ้งเตือน ลูกสาว สมใจ").performClick()
        compose.onNodeWithText("โทรสายด่วน 1441 (24 ชม.)").performClick()
        compose.onNodeWithText("ส่งให้ลูกหลานดู").performClick()
        assertEquals(1, notify); assertEquals(1, hotline); assertEquals(1, share)
    }

    @Test fun phoneResultReportOnce() {
        val reported = mutableListOf<String>()
        show { ResultScreen(result(CheckType.PHONE, "+855 12 345 678"), caregiver, {}, {}, {}, {}, {}, {}, { reported += it }) }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("รายงานว่าเบอร์นี้เป็นมิจฉาชีพ"))
        compose.onNodeWithText("รายงานว่าเบอร์นี้เป็นมิจฉาชีพ").performClick()
        compose.onNodeWithText("รายงานเบอร์นี้แล้ว").assertIsDisplayed().performClick() // second tap: no duplicate
        assertEquals(1, reported.size)
    }

    @Test fun safeResultHasNoCaregiverAlertOrHotline() {
        show { ResultScreen(result(CheckType.MESSAGE, "พรุ่งนี้แม่จะไปหาที่บ้านนะ ทำกับข้าวไว้ด้วย"), caregiver, {}, {}, {}, {}, {}, {}, {}) }
        assertTrue(compose.onAllNodesWithText("แจ้งเตือน ลูกสาว สมใจ").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("หยุด! อย่าทำตามข้อความนี้").fetchSemanticsNodes().isEmpty())
    }

    // ------------------------------------------------------------------ home

    @Test fun homeRowsOpenTheRightThings() {
        val checks = mutableListOf<Pair<CheckType, Boolean>>()
        var tx = 0; var history = 0; var opened: RiskResult? = null; var hotline = 0
        val h = listOf(result(CheckType.MESSAGE, dangerMsg))
        show {
            HomeScreen(caregiver, h, { t, v -> checks += t to v }, { tx++ }, { hotline++ }, {}, {},
                onOpenHistory = { history++ }, onOpenResult = { opened = it })
        }
        compose.onNodeWithContentDescription("แตะแล้วพูดสิ่งที่ได้รับ เพื่อตรวจ").performClick()
        compose.onNodeWithText("พิมพ์หรือวางข้อความ").performClick()
        compose.onNodeWithText("ลิงก์").performClick()
        compose.onNodeWithText("เบอร์โทร").performClick()
        compose.onNodeWithText("ก่อนโอนเงิน").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("ดูทั้งหมด"))
        compose.onNodeWithText("ดูทั้งหมด").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("สายด่วน 1441"))
        compose.onNodeWithText("สายด่วน 1441").performClick()
        assertEquals(
            listOf(CheckType.MESSAGE to true, CheckType.MESSAGE to false, CheckType.LINK to false, CheckType.PHONE to false),
            checks,
        )
        assertEquals(1, tx); assertEquals(1, history); assertEquals(1, hotline)
        assertTrue(opened == null) // only opened when a recent row is tapped
    }

    // ------------------------------------------------------------------ history

    @Test fun historyFilterAndClearAll() {
        var cleared = 0
        val items = listOf(
            result(CheckType.MESSAGE, dangerMsg).copy(analyzedAt = 3),
            result(CheckType.MESSAGE, "พรุ่งนี้แม่จะไปหาที่บ้านนะ").copy(analyzedAt = 2),
        )
        show { HistoryScreen(items, true, {}, { cleared++ }) }
        val dangerLabel = "อันตราย ${items.count { it.level == RiskLevel.DANGEROUS }}"
        compose.onNodeWithText(dangerLabel).performClick()
        compose.waitForIdle()
        // Only the dangerous entry remains visible.
        assertTrue(compose.onAllNodesWithText("พรุ่งนี้แม่จะไปหาที่บ้านนะ", substring = true).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("ลบประวัติทั้งหมด"))
        compose.onNodeWithText("ลบประวัติทั้งหมด").performClick()
        compose.onNodeWithText("ลบ").performClick()
        assertEquals(1, cleared)
    }

    // ------------------------------------------------------------------ settings

    @Test fun settingsCaregiverValidationAndSave() {
        var settings = AppSettings()
        val saved = mutableListOf<String>()
        show { SettingsScreen(settings, { settings = it(settings) }, { saved += it }) }
        compose.onNodeWithText("เบอร์โทรผู้ดูแล").performTextInput("123")
        compose.onNodeWithText("บันทึกผู้ดูแล").performClick()
        compose.onNodeWithText("เบอร์โทรควรมี 9–15 หลัก").assertIsDisplayed()
        assertTrue(saved.isEmpty())
        compose.onNodeWithText("เบอร์โทรผู้ดูแล").performTextInput("4567890")
        compose.onNodeWithText("บันทึกผู้ดูแล").performClick()
        assertEquals("1234567890", settings.caregiverPhone)
        assertEquals(listOf("บันทึกผู้ดูแลแล้ว"), saved)
    }

    @Test fun darkResult() {
        show(dark = true) { ResultScreen(result(CheckType.MESSAGE, dangerMsg), caregiver, {}, {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithText("หยุด! อย่าทำตามข้อความนี้").assertIsDisplayed()
    }

    @Test fun darkTransaction() {
        show(dark = true) { TransactionScreen(false, {}, {}) }
        compose.onNodeWithText("ขั้นที่ 1 จาก 4").assertIsDisplayed()
    }

    @Test fun darkSettings() {
        show(dark = true) { SettingsScreen(caregiver, {}, {}) }
        compose.onNodeWithText("ตั้งค่า").assertIsDisplayed()
    }

    @Test fun settingsRejectsBadEmail() {
        var settings = AppSettings()
        show { SettingsScreen(settings, { settings = it(settings) }, {}) }
        compose.onNodeWithText("เบอร์โทรผู้ดูแล").performTextInput("0812345678")
        compose.onNodeWithText("อีเมลผู้ดูแล (ไม่ใส่ก็ได้)").performTextInput("somjai@")
        compose.onNodeWithText("บันทึกผู้ดูแล").performClick()
        compose.onNodeWithText("รูปแบบอีเมลไม่ถูกต้อง").assertIsDisplayed()
        assertEquals("", settings.caregiverPhone)
    }

    @Test fun alertCountdownButtons() {
        var hang = 0; var keep = 0
        val st = com.scamsense.app.livecall.ScamAlert.State(
            caller = "02-123-4567", reason = "ขู่ว่าพัวพันคดี", scamType = null, score = 90,
            phase = com.scamsense.app.livecall.ScamAlert.Phase.COUNTDOWN, hangUpAt = System.currentTimeMillis() + 60_000,
            caregiverName = "ลูกสาว", caregiverPhone = "0812345678",
            sms = com.scamsense.app.livecall.ScamAlert.CaregiverStatus.SENT,
        )
        show { com.scamsense.app.ui.alert.ScamAlertContent(st, { hang++ }, { keep++ }, {}, {}, {}, {}, {}) }
        compose.onNodeWithText("หยุด! สายนี้คือมิจฉาชีพ").assertIsDisplayed()
        compose.onNodeWithText("ส่งข้อความแจ้ง ลูกสาว แล้ว").assertIsDisplayed()
        compose.onNodeWithText("วางสายเลย", substring = true).performClick()
        compose.onNodeWithText("ยกเลิก ฉันรู้จักคนนี้").performClick()
        assertEquals(1, hang); assertEquals(1, keep)
    }

    @Test fun alertAfterHangUpOffersFamilyActions() {
        var call = 0; var mail = 0; var hotline = 0
        val st = com.scamsense.app.livecall.ScamAlert.State(
            caller = "", reason = "", scamType = null, score = 90, phase = com.scamsense.app.livecall.ScamAlert.Phase.HUNG_UP,
            caregiverName = "ลูกสาว", caregiverPhone = "0812345678", caregiverEmail = "a@b.co",
        )
        show { com.scamsense.app.ui.alert.ScamAlertContent(st, {}, {}, {}, { call++ }, { mail++ }, { hotline++ }, {}) }
        compose.onNodeWithText("วางสายให้แล้ว").assertIsDisplayed()
        compose.onNodeWithText("โทรหา ลูกสาว").performClick()
        compose.onNodeWithText("ส่งอีเมลแจ้ง ลูกสาว").performClick()
        compose.onNodeWithText("โทรสายด่วน 1441").performClick()
        assertEquals(listOf(1, 1, 1), listOf(call, mail, hotline))
    }

    @Test fun deleteInstalledModelAsksThenRemovesTheFile() {
        val ctx = compose.activity
        val f = com.scamsense.app.livecall.WhisperModels.file(ctx, com.scamsense.app.livecall.WhisperModel.FAST)
        java.io.RandomAccessFile(f, "rw").use { it.setLength(25_000_000); it.seek(0); it.write(byteArrayOf(0x6c, 0x6d, 0x67, 0x67)) }
        assertTrue(com.scamsense.app.livecall.WhisperModels.isInstalled(ctx, com.scamsense.app.livecall.WhisperModel.FAST))
        show {
            androidx.compose.foundation.layout.Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                com.scamsense.app.ui.screens.LiveGuardSection(
                    AppSettings(),
                    com.scamsense.app.ui.screens.LiveGuardState(supported = true, shizuku = com.scamsense.app.livecall.ShizukuGate.Status.READY,
                        phonePermission = true, modelInstalled = true, nativeAvailable = true),
                    downloadProgress = null, onUpdate = {}, onDownloadModel = {}, onRefresh = {},
                )
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("ลบรุ่นนี้"))
        compose.onNodeWithText("\"เร็ว\" · 25 MB · ใช้อยู่").assertExists()
        compose.onNodeWithText("ลบรุ่นนี้").performClick()
        compose.onNodeWithText("ยกเลิก").assertExists()
        compose.onNodeWithText("ลบ").performClick()
        compose.waitForIdle()
        assertFalse(f.exists())
    }

    /** Regression: two checks with the same timestamp crashed the list (duplicate LazyColumn key). */
    @Test fun historyWithSameTimestampDoesNotCrash() {
        val r = result(CheckType.MESSAGE, dangerMsg).copy(analyzedAt = 1_700_000_000_000)
        show { HistoryScreen(listOf(r, r.copy(inputPreview = "อีกรายการ"), r), true, {}, {}) }
        compose.onNodeWithText("ประวัติ").assertIsDisplayed()
    }

    private fun <T : Any> assertNotNullAndGet(v: T?): T { assertNotNull(v); return v!! }
}

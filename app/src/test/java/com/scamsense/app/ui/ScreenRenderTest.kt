package com.scamsense.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.scamsense.app.StartupState
import com.scamsense.app.data.AppSettings
import com.scamsense.app.data.withBlocked
import com.scamsense.app.data.TextScale
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.ScamAnalyzer
import com.scamsense.core.engine.TransactionInput
import com.scamsense.core.engine.TransactionSituation
import com.scamsense.app.ui.screens.CallGuardScreen
import com.scamsense.app.ui.screens.CallLogScreen
import com.scamsense.app.ui.screens.LiveGuardSection
import com.scamsense.app.ui.screens.LiveGuardState
import com.scamsense.app.livecall.ShizukuGate
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.scamsense.app.ui.screens.CheckScreen
import com.scamsense.core.api.CallOutcome
import com.scamsense.core.api.CallRecordDto
import com.scamsense.app.ui.screens.HistoryScreen
import com.scamsense.app.ui.screens.HomeScreen
import com.scamsense.app.ui.screens.LoadingScreen
import com.scamsense.app.ui.screens.ResultScreen
import com.scamsense.app.ui.screens.SettingsScreen
import com.scamsense.app.ui.screens.TransactionScreen
import com.scamsense.app.ui.theme.ScamSenseTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every screen with real Compose + native Android graphics (Robolectric) to
 * catch crashes/layout bugs and to produce reviewable screenshots in
 * app/build/screenshots/. Device: 411×891dp (typical modern Android phone).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenRenderTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val analyzer = ScamAnalyzer()
    private val caregiver = AppSettings(caregiverName = "ลูกสาว สมใจ", caregiverPhone = "0812345678")

    private fun result(type: CheckType, text: String): RiskResult =
        (analyzer.analyze(type, text) as AnalysisOutcome.Success).result

    private val dangerMsg = "ติดต่อจากสถานีตำรวจ บัญชีของท่านพัวพันคดีฟอกเงิน ต้องโอนเงินไปบัญชีปลอดภัยเพื่อตรวจสอบ ห้ามวางสาย ห้ามบอกใคร"
    private val parcelMsg = "พัสดุของท่านจัดส่งไม่สำเร็จ กรุณาอัปเดตที่อยู่และชำระค่าธรรมเนียม 25 บาท ที่ https://thpost-delivery.top/pay"

    private fun shoot(name: String, dark: Boolean = false, scale: Float = 1.0f, content: @Composable () -> Unit) {
        compose.setContent {
            ScamSenseTheme(darkTheme = dark, textScale = scale) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500) // let entry animations (gauge count-up) finish
        compose.waitForIdle()
        val bmp = compose.activity.saveScreenshot(name)
        assertTrue(bmp.width > 0 && bmp.height > 0)
    }

    @Test fun loading() = shoot("01_loading") {
        LoadingScreen(StartupState(ready = false, progress = 0.7f, status = "กำลังเตรียมฐานข้อมูลกลโกง…"))
    }

    @Test fun home() {
        shoot("02_home") {
            HomeScreen(caregiver, { _, _ -> }, {}, {}, {}, {})
        }
        compose.onNodeWithText("แตะแล้วพูด").assertIsDisplayed()
        compose.onNodeWithText("ก่อนโอนเงิน").assertIsDisplayed()
        // Past checks live under the History tab, not on Home.
        assertTrue(compose.onAllNodesWithText("ดูทั้งหมด").fetchSemanticsNodes().isEmpty())
    }

    @Test fun homeListeningStopped() {
        shoot("02c_home_listening_stopped") {
            HomeScreen(caregiver, { _, _ -> }, {}, {}, {}, {},
                listenProblem = com.scamsense.app.livecall.ListenHealth.Problem.HELPER_DOWN)
        }
        compose.onNodeWithText("ต่อ Wi‑Fi แล้วแตะเพื่อเปิดใหม่").assertIsDisplayed()
    }

    @Test fun homeNoCaregiverDark() = shoot("02b_home_dark", dark = true) {
        HomeScreen(AppSettings(), { _, _ -> }, {}, {}, {}, {})
    }

    @Test fun checkMessage() = shoot("03_check_message") {
        CheckScreen(CheckType.MESSAGE, false, dangerMsg, false, null, {}, {}, {})
    }

    @Test fun checkPhoneWithError() = shoot("03b_check_phone_error") {
        CheckScreen(CheckType.PHONE, false, "abc", false, "ไม่พบเบอร์โทร กรุณาพิมพ์เบอร์ เช่น 081-234-5678", {}, {}, {})
    }

    @Test fun analyzing() = shoot("04_analyzing") {
        CheckScreen(CheckType.MESSAGE, false, dangerMsg, true, null, {}, {}, {})
    }

    @Test fun resultDangerBlocked() {
        shoot("05_result_danger") {
            ResultScreen(result(CheckType.MESSAGE, dangerMsg), caregiver, {}, {}, {}, {}, {}, {}, {})
        }
        compose.onNodeWithText("หยุด! อย่าทำตามข้อความนี้").assertIsDisplayed()
    }

    @Test fun resultParcelLink() = shoot("05b_result_parcel") {
        ResultScreen(result(CheckType.MESSAGE, parcelMsg), AppSettings(), {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun resultSuspiciousPhone() = shoot("06_result_suspicious_phone") {
        ResultScreen(result(CheckType.PHONE, "+855 12 345 678"), caregiver, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun resultSafe() = shoot("07_result_safe") {
        ResultScreen(result(CheckType.MESSAGE, "พรุ่งนี้แม่จะไปหาที่บ้านนะ ทำกับข้าวไว้ด้วย คิดถึงหลาน"), caregiver, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun resultDangerDark() = shoot("05c_result_danger_dark", dark = true) {
        ResultScreen(result(CheckType.LINK, "https://scb-thailand-verify.top/account"), caregiver, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun transaction() = shoot("08_transaction") {
        TransactionScreen(false, {}, {})
    }

    @Test fun transactionResult() = shoot("08b_transaction_result") {
        val r = analyzer.analyzeTransaction(
            TransactionInput(80_000.0, false, setOf(TransactionSituation.SAFE_ACCOUNT, TransactionSituation.AUTHORITY_CLAIM)),
        )
        ResultScreen(r, caregiver, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun history() = shoot("09_history") {
        HistoryScreen(
            listOf(
                result(CheckType.MESSAGE, dangerMsg),
                result(CheckType.LINK, "bit.ly/3xYz9"),
                result(CheckType.PHONE, "081-234-5678"),
                result(CheckType.MESSAGE, parcelMsg),
            ).mapIndexed { i, r -> r.copy(analyzedAt = r.analyzedAt - i * 3_600_000L) },
            true, {}, {},
        )
    }

    @Test fun historyEmpty() = shoot("09b_history_empty") { HistoryScreen(emptyList(), true, {}, {}) }

    @Test fun settings() = shoot("10_settings") {
        SettingsScreen(caregiver.copy(customBlockWords = listOf("บัญชีปลอดภัย", "โครงการพิเศษ")), {}, {})
    }

    @Test fun homeExtraLargeText() = shoot("11_home_xl_text", scale = TextScale.EXTRA_LARGE.factor) {
        HomeScreen(caregiver, { _, _ -> }, {}, {}, {}, {})
    }

    @Test fun callGuardSetup() = shoot("12_call_guard") {
        CallGuardScreen(AppSettings(), false, {}, { _, _ -> }, {}, {}, {}, {})
    }

    @Test fun callGuardPaired() = shoot("12b_call_guard_paired") {
        CallGuardScreen(
            AppSettings(assistantServer = "https://assist.example.com", assistantToken = "t".repeat(43),
                assistantNumber = "+6621234567", assistantName = "สมศรี", forwardingConfirmed = true),
            false, {}, { _, _ -> }, {}, {}, {}, {},
        )
    }

    @Test fun liveGuardSetup() = shoot("14_live_guard") {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        ) {
            LiveGuardSection(
                AppSettings(liveGuardEnabled = false),
                LiveGuardState(supported = true, shizuku = ShizukuGate.Status.READY, phonePermission = true,
                    modelInstalled = false, nativeAvailable = true),
                downloadProgress = 0.42f, onUpdate = {}, onDownloadModel = {}, onRefresh = {},
            )
        }
    }

    @Test fun liveGuardNeedsShizuku() {
        shoot("14b_live_guard_install") {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
            ) {
                LiveGuardSection(
                    AppSettings(),
                    LiveGuardState(supported = true, shizuku = ShizukuGate.Status.NOT_INSTALLED, phonePermission = false,
                        modelInstalled = false, nativeAvailable = true),
                    downloadProgress = null, onUpdate = {}, onDownloadModel = {}, onRefresh = {},
                )
            }
        }
        // Built-in pairing is the main path; Shizuku is an alternative behind a toggle.
        compose.onNodeWithText("ตั้งค่าทีละขั้น (5 ขั้น)").assertExists()
        compose.onNodeWithText("หรือใช้แอป Shizuku แทน (ทางเลือก)").performClick()
        compose.onNodeWithText("ดูวิธีเปิด Shizuku ทีละขั้น").performClick()
        compose.onNodeWithText("ขั้นที่ 1 จาก 7").assertExists()
        compose.onNodeWithText("ถัดไป").performClick()
        compose.onNodeWithText("ขั้นที่ 2 จาก 7").assertExists()
    }

    @Test fun blockedNumbers() = shoot("13b_blocked_numbers") {
        val now = System.currentTimeMillis()
        val settings = AppSettings(blockedNumbers = listOf("0811111111"))
            .withBlocked(listOf("+66899990000"), com.scamsense.app.data.BlockSource.LIVE_CALL, now - 86_400_000)
            .withBlocked(listOf("0655550000"), com.scamsense.app.data.BlockSource.MESSAGE, now - 3_600_000)
        com.scamsense.app.ui.screens.BlockedNumbersScreen(
            settings = settings,
            calls = listOf(
                com.scamsense.app.data.BlockedCall("+66899990000", now - 600_000, false, "เบอร์นี้คุณเคยรายงานว่าเป็นมิจฉาชีพ"),
                com.scamsense.app.data.BlockedCall("0655550000", now - 1_800_000, true, "หยุดการโทรกลับหาเบอร์มิจฉาชีพ"),
            ),
            onUnblock = {}, onRestore = {}, onAdd = {}, onClearCalls = {}, onBack = {},
        )
    }

    @Test fun unblockAsksFirst() {
        var unblocked: String? = null
        compose.setContent {
            ScamSenseTheme {
                com.scamsense.app.ui.screens.BlockedNumbersScreen(
                    settings = AppSettings().withBlocked(listOf("0899990000"), com.scamsense.app.data.BlockSource.CHECK),
                    calls = emptyList(), onUnblock = { unblocked = it }, onRestore = {}, onAdd = {}, onClearCalls = {}, onBack = {},
                )
            }
        }
        compose.onNodeWithText("ปลดบล็อก").performClick()
        assertTrue("nothing is unblocked before confirming", unblocked == null)
        compose.onNodeWithText("ปลดบล็อก 089-999-0000?").assertIsDisplayed()
        compose.onNodeWithText("ไม่ปลด เก็บไว้").performClick()
        assertTrue(unblocked == null)
    }

    @Test fun callLog() = shoot("13_call_log") {
        val now = System.currentTimeMillis()
        CallLogScreen(
            listOf(
                CallRecordDto(1, "+66899990000", now - 120_000, CallOutcome.BLOCKED, 100, "DANGEROUS", "แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ",
                    listOf("ให้โอนเงินไป \"บัญชีปลอดภัย\"", "ขู่ว่าคุณพัวพันคดี"),
                    listOf("ผมโทรจากสถานีตำรวจ บัญชีคุณพัวพันคดีฟอกเงิน", "ต้องโอนเงินไปบัญชีปลอดภัยเพื่อตรวจสอบ")),
                CallRecordDto(2, "+66812220000", now - 3_600_000, CallOutcome.CONNECTED, 0, "SAFE", null, emptyList(),
                    listOf("โทรจากคลินิกทันตกรรม เรื่องนัดทำฟัน")),
                CallRecordDto(3, "+66655550000", now - 7_200_000, CallOutcome.MESSAGE_TAKEN, 47, "SUSPICIOUS", "เงินกู้ปลอม",
                    listOf("เสนอเงินกู้อนุมัติง่ายผิดปกติ"), listOf("มีสินเชื่อ อนุมัติไว แอดไลน์ได้เลยครับ")),
            ),
            false, {}, {}, {},
        )
    }

    // ---- QA: extra-large text and dark variants, to catch clipped or overflowing text
    @Test fun resultDangerXl() = shoot("30_result_xl", scale = TextScale.EXTRA_LARGE.factor) {
        ResultScreen(result(CheckType.MESSAGE, dangerMsg), caregiver, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun transactionXl() = shoot("31_transaction_xl", scale = TextScale.EXTRA_LARGE.factor) { TransactionScreen(false, {}, {}) }

    @Test fun settingsXl() = shoot("32_settings_xl", scale = TextScale.EXTRA_LARGE.factor) { SettingsScreen(caregiver, {}, {}) }

    @Test fun settingsDark() = shoot("33_settings_dark", dark = true) { SettingsScreen(caregiver, {}, {}) }

    @Test fun historyDark() = shoot("34_history_dark", dark = true) {
        HistoryScreen(listOf(result(CheckType.MESSAGE, dangerMsg), result(CheckType.MESSAGE, parcelMsg)), true, {}, {})
    }

    @Test fun liveGuardXl() = shoot("35_live_guard_xl", scale = TextScale.EXTRA_LARGE.factor) {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        ) {
            LiveGuardSection(
                AppSettings(),
                LiveGuardState(supported = true, shizuku = ShizukuGate.Status.NOT_INSTALLED, phonePermission = false,
                    modelInstalled = false, nativeAvailable = true),
                downloadProgress = null, onUpdate = {}, onDownloadModel = {}, onRefresh = {},
            )
        }
    }

    @Test fun callGuardDark() = shoot("36_call_guard_dark", dark = true) {
        CallGuardScreen(AppSettings(), false, {}, { _, _ -> }, {}, {}, {}, {})
    }

    // ---- full-screen scam warning
    private fun alert(phase: com.scamsense.app.livecall.ScamAlert.Phase, sms: com.scamsense.app.livecall.ScamAlert.CaregiverStatus) =
        com.scamsense.app.livecall.ScamAlert.State(
            caller = "02-123-4567", reason = "ให้โอนเงินไป \"บัญชีปลอดภัย\"", scamType = "แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ", score = 96,
            phase = phase, hangUpAt = System.currentTimeMillis() + 4_000, caregiverName = "ลูกสาว สมใจ", caregiverPhone = "0812345678",
            caregiverEmail = "somjai@gmail.com", sms = sms,
        )

    @Test fun alertCountdown() = shoot("40_alert_countdown", dark = true) {
        com.scamsense.app.ui.alert.ScamAlertContent(alert(com.scamsense.app.livecall.ScamAlert.Phase.COUNTDOWN,
            com.scamsense.app.livecall.ScamAlert.CaregiverStatus.SENT), {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun alertHungUp() = shoot("41_alert_hung_up", dark = true) {
        com.scamsense.app.ui.alert.ScamAlertContent(alert(com.scamsense.app.livecall.ScamAlert.Phase.HUNG_UP,
            com.scamsense.app.livecall.ScamAlert.CaregiverStatus.SENT), {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun alertHangUpFailedXl() = shoot("42_alert_failed_xl", dark = true, scale = TextScale.EXTRA_LARGE.factor) {
        com.scamsense.app.ui.alert.ScamAlertContent(alert(com.scamsense.app.livecall.ScamAlert.Phase.HANG_UP_FAILED,
            com.scamsense.app.livecall.ScamAlert.CaregiverStatus.FAILED), {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun settingsCaregiverSaved() = shoot("43_settings_caregiver") {
        SettingsScreen(caregiver.copy(caregiverEmail = "somjai@gmail.com"), {}, {})
    }

    // ---- "stop before you transfer"
    @Test fun transferWarningDangerous() = shoot("44_transfer_warning", dark = true) {
        val now = System.currentTimeMillis()
        com.scamsense.app.ui.alert.TransferWarningContent(
            com.scamsense.app.guard.RiskWindow(now - 4 * 60_000L, now + 26 * 60_000L, "02-123-4567", true,
                com.scamsense.app.guard.RiskWindow.Source.LIVE_CALL, "แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ"),
            "K PLUS", "ลูกสาว สมใจ", "0812345678", now, {}, {}, {}, {},
        )
    }

    @Test fun transferWarningUnknownCallXl() = shoot("45_transfer_unknown_xl", dark = true, scale = TextScale.EXTRA_LARGE.factor) {
        val now = System.currentTimeMillis()
        com.scamsense.app.ui.alert.TransferWarningContent(
            com.scamsense.app.guard.RiskWindow(now - 30_000L, now + 20 * 60_000L, "ไม่แสดงเบอร์", false,
                com.scamsense.app.guard.RiskWindow.Source.UNKNOWN_CALL),
            "SCB EASY", "", "", now, {}, {}, {}, {},
        )
    }

    @Test fun transferGuardSection() = shoot("46_transfer_guard_card") {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        ) {
            com.scamsense.app.ui.screens.TransferGuardSection(AppSettings(), {}, 0, {}, usageAccessOverride = false)
        }
    }

    // ---- app check
    private fun scanResult(vararg apps: com.scamsense.app.guard.RiskyApp) =
        com.scamsense.app.guard.AppScanner.Result(187, apps.toList(), System.currentTimeMillis())

    @Test fun appScanFound() = shoot("47_app_scan_found") {
        val anydesk = com.scamsense.app.guard.AppRisk.assess(com.scamsense.app.guard.AppFacts(
            "com.anydesk.anydeskandroid", "AnyDesk", installer = "com.android.vending", accessibilityEnabled = true))!!
        val fake = com.scamsense.app.guard.AppRisk.assess(com.scamsense.app.guard.AppFacts(
            "com.land.dept.th", "กรมที่ดิน", installer = null, deviceAdmin = true, readsSms = true))!!
        com.scamsense.app.ui.screens.AppScanScreen(onBack = {}, resultOverride = scanResult(anydesk, fake))
    }

    @Test fun appScanClean() = shoot("48_app_scan_clean") {
        com.scamsense.app.ui.screens.AppScanScreen(onBack = {}, resultOverride = scanResult())
    }

    // ---- AI message checker (downloaded model)
    @Composable
    private fun aiRows(installed: Boolean, supported: Boolean = true, progress: Float? = null, onDelete: () -> Unit = {}) =
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
            com.scamsense.app.ui.screens.MessageAiRows(AppSettings(), {}, progress, {}, onDelete,
                installed = installed, supportedOverride = supported)
        }

    @Test fun messageAiOffersDownload() {
        shoot("52_message_ai_download") { aiRows(installed = false) }
        compose.onNodeWithText("ดาวน์โหลด (", substring = true).assertIsDisplayed()
    }

    @Test fun messageAiDownloading() {
        shoot("52b_message_ai_progress") { aiRows(installed = false, progress = 0.42f) }
        compose.onNodeWithText("กำลังดาวน์โหลด 42%").assertIsDisplayed()
    }

    @Test fun messageAiInstalledDeleteAsksFirst() {
        var deleted = false
        shoot("52c_message_ai_installed") { aiRows(installed = true, onDelete = { deleted = true }) }
        compose.onNodeWithText("ใช้ AI ช่วยตรวจข้อความ").assertIsDisplayed()
        compose.onNodeWithText("ลบ (", substring = true).performClick()
        compose.onNodeWithText("ลบ AI ตรวจข้อความ?").assertIsDisplayed()
        assertTrue(!deleted)
        compose.onNodeWithText("ลบ").performClick()
        assertTrue(deleted)
    }

    @Test fun messageAiFailedShowsPlainReasonAndRetry() {
        var tested = false
        shoot("52f_message_ai_failed") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
                com.scamsense.app.ui.screens.MessageAiRows(AppSettings(), {}, null, {}, {}, installed = true,
                    status = com.scamsense.app.ai.MessageAi.Status.Failed("ใช้งานไม่ได้บนเครื่องนี้", "load: java.lang.NoClassDefFoundError: T1.d"),
                    onTest = { tested = true }, supportedOverride = true)
            }
        }
        compose.onNodeWithText("ใช้งานไม่ได้บนเครื่องนี้").assertIsDisplayed()
        compose.onAllNodesWithText("NoClassDefFoundError", substring = true).assertCountEquals(0)
        compose.onNodeWithText("ลองอีกครั้ง").performClick()
        assertTrue(tested)
    }

    @Test fun messageAiReady() {
        shoot("52g_message_ai_ready") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
                com.scamsense.app.ui.screens.MessageAiRows(AppSettings(), {}, null, {}, {}, installed = true,
                    status = com.scamsense.app.ai.MessageAi.Status.Ready(0.999f, 1800), supportedOverride = true)
            }
        }
        compose.onNodeWithText("พร้อมใช้งาน").assertIsDisplayed()
        compose.onNodeWithText("ทดสอบ").assertIsDisplayed()
    }

    @Test fun messageAiOffersUpdateFromV1() {
        var downloads = 0
        shoot("52h_message_ai_update") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
                com.scamsense.app.ui.screens.MessageAiRows(AppSettings(), {}, null, { downloads++ }, {}, installed = true,
                    updateAvailable = true, supportedOverride = true)
            }
        }
        compose.onNodeWithText("ใช้ AI ช่วยตรวจข้อความ").assertIsDisplayed()
        compose.onNodeWithText("อัปเดต AI (", substring = true).performClick()
        assertTrue(downloads == 1)
    }

    @Test fun messageAiUpdateShowsProgress() {
        shoot("52i_message_ai_update_progress") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
                com.scamsense.app.ui.screens.MessageAiRows(AppSettings(), {}, 0.3f, {}, {}, installed = true,
                    updateAvailable = true, supportedOverride = true)
            }
        }
        compose.onNodeWithText("กำลังดาวน์โหลด 30%").assertIsDisplayed()
    }

    @Test fun messageAiUnsupported() {
        shoot("52d_message_ai_unsupported") { aiRows(installed = false, supported = false) }
        compose.onNodeWithText("เครื่องนี้ไม่รองรับ", substring = true).assertIsDisplayed()
    }

    @Test fun resultFlaggedByAi() {
        val ai = ScamAnalyzer(messageModel = { com.scamsense.core.ai.MessageModel { 0.95f } })
        val r = (ai.analyze(CheckType.MESSAGE, "โปรห้ามพลาด กดเลย p48q.com/fop") as AnalysisOutcome.Success).result
        shoot("52e_result_ai") { ResultScreen(r, caregiver, {}, {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithText(ScamAnalyzer.AI_TITLE, substring = true).assertExists()
    }

    @Test fun settingsMessageGuardNeedsAccess() = shoot("49_settings_message_guard") {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
            com.scamsense.app.ui.screens.MessageGuardRows(AppSettings(), {}, accessOverride = false)
        }
    }

    @Test fun historyWithWeekStats() = shoot("50_history_week_stats") {
        HistoryScreen(listOf(result(CheckType.MESSAGE, dangerMsg)), true, {}, {},
            weekStats = mapOf(com.scamsense.app.guard.ProtectionStats.Event.SCAM_CALL to 2,
                com.scamsense.app.guard.ProtectionStats.Event.DANGEROUS_MESSAGE to 3,
                com.scamsense.app.guard.ProtectionStats.Event.TRANSFER_WARNING to 1))
    }

    @Test fun callBackBlocked() = shoot("51_call_back_blocked", dark = true) {
        com.scamsense.app.ui.alert.CallBackBlockedContent("021234567", "ลูกสาว สมใจ", "0812345678", {}, {}, {}, {})
    }

    @Test fun liveGuardPairedHelperStopped() = shoot("14c_live_guard_paired") {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        ) {
            LiveGuardSection(
                AppSettings(),
                LiveGuardState(supported = true, shizuku = ShizukuGate.Status.NOT_INSTALLED, phonePermission = true,
                    modelInstalled = true, nativeAvailable = true, builtInPaired = true, autoEnable = false, helperRunning = false),
                downloadProgress = null, onUpdate = {}, onDownloadModel = {}, onRefresh = {},
            )
        }
    }

    @Test fun checkScreenExampleChipFillsText() {
        var analyzed: String? = null
        compose.setContent {
            ScamSenseTheme { CheckScreen(CheckType.MESSAGE, false, null, false, null, { analyzed = it }, {}, {}) }
        }
        compose.onNodeWithText("ตัวอย่าง: พัสดุ").performClick()
        compose.onNodeWithText("ตรวจสอบเลย").performClick()
        assertTrue(analyzed?.contains("พัสดุ") == true)
    }
}

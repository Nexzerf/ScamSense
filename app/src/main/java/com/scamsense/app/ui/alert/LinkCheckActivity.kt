package com.scamsense.app.ui.alert

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.guard.FlaggedLinks
import com.scamsense.app.guard.LinkGuard
import com.scamsense.app.guard.LinkGuardPolicy
import com.scamsense.app.guard.LinkGuardPolicy.Verdict
import com.scamsense.app.guard.ProtectionStats
import com.scamsense.app.livecall.CaregiverAlert
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.app.util.Intents
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.UserRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The phone's link opener while link checking is on ([LinkGuard]). Every tapped web link
 * arrives here. A safe link is handed to the real browser at once, with nothing on screen
 * (transparent window); a risky one is stopped with a full-screen warning. Checking is local
 * (the same rules as the "check a link" screen); the link is not sent anywhere.
 */
class LinkCheckActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri == null || uri.scheme?.lowercase() !in setOf("http", "https")) { finish(); return }
        val url = uri.toString()
        val container = (application as ScamSenseApplication).container
        lifecycleScope.launch {
            val settings = container.settingsRepository.ensureLoaded()
            val (result, flagged) = withContext(Dispatchers.Default) {
                val r = runCatching {
                    container.analyzer.analyze(CheckType.LINK, url, UserRules(settings.customBlockWords, settings.blockedNumbers))
                }.getOrNull() as? AnalysisOutcome.Success
                r?.result to FlaggedLinks.find(this@LinkCheckActivity, url)
            }
            val verdict = LinkGuardPolicy.decide(result?.level, flagged)
            if (verdict == Verdict.OPEN) { open(uri); return@launch }
            ProtectionStats.record(this@LinkCheckActivity, ProtectionStats.Event.LINK_BLOCKED, System.currentTimeMillis())
            show(uri, verdict, result, flagged)
        }
    }

    private fun open(uri: Uri) {
        if (!LinkGuard.forward(this, uri, intent)) {
            Toast.makeText(this, "ไม่พบเบราว์เซอร์สำหรับเปิดลิงก์", Toast.LENGTH_LONG).show()
        }
        finish()
    }

    private fun show(uri: Uri, verdict: Verdict, result: RiskResult?, flagged: FlaggedLinks.Entry?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finish()
        })
        val settingsFlow = (application as ScamSenseApplication).container.settingsRepository.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle()
            ScamSenseTheme(darkTheme = true, textScale = settings.textScale.factor) {
                LinkWarningContent(
                    host = uri.host.orEmpty(),
                    verdict = verdict,
                    reasons = result?.signals?.map { it.title }.orEmpty(),
                    fromMessage = flagged?.from,
                    caregiverName = settings.caregiverName, caregiverPhone = settings.caregiverPhone,
                    onClose = ::finish,
                    onCallCaregiver = { Intents.dial(this, settings.caregiverPhone) },
                    onHotline = { Intents.dial(this, Intents.AOC_HOTLINE) },
                    onOpenAnyway = {
                        if (verdict == Verdict.BLOCK && settings.hasCaregiver && settings.alertCaregiverSms &&
                            CaregiverAlert.hasSmsPermission(this)) {
                            val text = caregiverMessage(uri.host.orEmpty(), flagged?.from, System.currentTimeMillis())
                            val app = applicationContext
                            lifecycleScope.launch(Dispatchers.IO) {
                                val res = CaregiverAlert.sendSmsConfirmed(app, settings.caregiverPhone, text)
                                com.scamsense.app.livecall.adb.AdbLog.add("link guard SMS: ${res.outcome} ${res.detail}")
                            }
                        }
                        open(uri)
                    },
                )
            }
        }
    }

    companion object {
        /** Caregiver SMS: a link OnTumMai blocked was opened anyway. */
        fun caregiverMessage(host: String, from: String?, at: Long): String {
            val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(at))
            val src = from?.takeIf { it.isNotBlank() }?.let { " (จากข้อความของ $it)" }.orEmpty()
            return "OnTumMai แจ้งเตือน: เจ้าของเครื่องกดเปิดลิงก์ $host$src ที่ระบบเตือนว่าอันตราย เวลา $time น. " +
                "อาจเป็นเว็บหลอกให้กรอกรหัสหรือติดตั้งแอป กรุณาโทรหาโดยเร็ว"
        }
    }
}

@Composable
fun LinkWarningContent(
    host: String,
    verdict: Verdict,
    reasons: List<String>,
    fromMessage: String?,
    caregiverName: String,
    caregiverPhone: String,
    onClose: () -> Unit,
    onCallCaregiver: () -> Unit,
    onHotline: () -> Unit,
    onOpenAnyway: () -> Unit,
) {
    val block = verdict == Verdict.BLOCK
    GuardWarningScreen(
        dangerous = block, icon = Icons.Rounded.GppBad,
        title = if (block) "หยุด! ลิงก์นี้อันตราย" else "ลิงก์นี้น่าสงสัย",
        lines = listOfNotNull(
            host.takeIf { it.isNotBlank() }?.let { "เว็บ $it" },
            fromMessage?.let { "มาจากข้อความ${if (it.isBlank()) "" else "ของ $it "}ที่ OnTumMai เตือนว่า${if (block) "หลอกลวง" else "น่าสงสัย"}" },
        ) + reasons.take(3),
        adviceTitle = "เว็บแบบนี้มักหลอกให้",
        advice = listOf(
            "กรอกรหัสผ่าน รหัส OTP หรือเลขบัตร",
            "ติดตั้งแอปที่ควบคุมมือถือแล้วดูดเงิน",
            "ไม่แน่ใจ ปิดไว้ก่อน แล้วโทรถาม{name}",
        ),
        safeLabel = "ไม่เปิดลิงก์นี้",
        onSafe = onClose,
        caregiverName = caregiverName, caregiverPhone = caregiverPhone,
        onCallCaregiver = onCallCaregiver, onHotline = onHotline,
        continueLabel = if (block) "เปิดต่อ ฉันเข้าใจความเสี่ยง" else "เปิดต่อ",
        holdSeconds = LinkGuardPolicy.holdSeconds(verdict),
        onContinue = onOpenAnyway,
    )
}

package com.scamsense.app.ui.alert

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.guard.RiskWindow
import com.scamsense.app.guard.RiskWindows
import com.scamsense.app.guard.TransferGuardPolicy
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.app.util.Intents
import kotlinx.coroutines.delay

/**
 * Opens over a banking app when it is started soon after a scam-like call or message:
 * "stop, call your family first". Leaving is one big button; continuing to the bank app
 * is possible after a short pause, so the user is never locked out of their own money.
 */
class TransferWarningActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val window = RiskWindows.current(this)
        if (window == null) { finish(); return }
        // Back leaves the bank app: the safe choice.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
        val appLabel = intent.getStringExtra(EXTRA_APP).orEmpty()
        val settingsFlow = (application as ScamSenseApplication).container.settingsRepository.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle()
            ScamSenseTheme(darkTheme = true, textScale = settings.textScale.factor) {
                TransferWarningContent(
                    window = window,
                    appLabel = appLabel,
                    caregiverName = settings.caregiverName,
                    caregiverPhone = settings.caregiverPhone,
                    now = System.currentTimeMillis(),
                    onLeave = ::leave,
                    onCallCaregiver = { Intents.dial(this, settings.caregiverPhone) },
                    onHotline = { Intents.dial(this, Intents.AOC_HOTLINE) },
                    onContinue = {
                        RiskWindows.snooze(this, System.currentTimeMillis() + TransferGuardPolicy.SNOOZE_MS)
                        finish()
                    },
                )
            }
        }
    }

    /** Out of the bank app, to the home screen. */
    private fun leave() {
        runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    companion object {
        private const val EXTRA_APP = "app"

        fun intent(context: Context, appLabel: String): Intent =
            Intent(context, TransferWarningActivity::class.java)
                .putExtra(EXTRA_APP, appLabel)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

private val AmberWarn = Color(0xFFB45309)
private val AmberDeep = Color(0xFF6B3006)

@Composable
fun TransferWarningContent(
    window: RiskWindow,
    appLabel: String,
    caregiverName: String,
    caregiverPhone: String,
    now: Long,
    onLeave: () -> Unit,
    onCallCaregiver: () -> Unit,
    onHotline: () -> Unit,
    onContinue: () -> Unit,
) {
    val dangerous = window.dangerous
    val accent = if (dangerous) AlertRed else AmberWarn
    val bg = Brush.verticalGradient(if (dangerous) listOf(AlertRed, AlertRedDeep) else listOf(AmberWarn, AmberDeep))
    var hold by remember { mutableIntStateOf(TransferGuardPolicy.holdSeconds(dangerous)) }
    LaunchedEffect(Unit) { while (hold > 0) { delay(1_000); hold-- } }
    val minutes = ((now - window.startedAt) / 60_000).coerceAtLeast(0)
    val ago = if (minutes < 1) "เมื่อสักครู่" else "เมื่อ $minutes นาทีที่แล้ว"
    val number = when {
        window.who.isBlank() -> "ที่ไม่รู้จัก"
        window.who.none { it.isDigit() } -> "ที่ซ่อนไว้"
        else -> window.who
    }
    val what = when (window.source) {
        RiskWindow.Source.LIVE_CALL -> "คุณเพิ่งคุยกับเบอร์ $number $ago ซึ่ง ScamSense ฟังแล้วเข้าข่ายมิจฉาชีพ"
        RiskWindow.Source.UNKNOWN_CALL -> "คุณเพิ่งรับสายจากเบอร์ $number $ago"
        RiskWindow.Source.MESSAGE -> "คุณเพิ่งได้รับข้อความที่เข้าข่ายหลอกลวง $ago"
    }
    val name = caregiverName.ifBlank { "ลูกหลาน" }

    Box(Modifier.fillMaxSize().background(bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text("ScamSense", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(vertical = 12.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PulseIcon(Icons.Rounded.MoneyOff, pulse = true)
                Spacer(Modifier.height(22.dp))
                Text(
                    if (dangerous) "หยุดก่อนโอนเงิน!" else "ก่อนโอนเงิน ตรวจให้แน่ใจ",
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive },
                )
                Spacer(Modifier.height(10.dp))
                Text(what + if (appLabel.isNotBlank()) " แล้วกำลังเปิดแอป $appLabel" else "",
                    style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.92f), textAlign = TextAlign.Center)
                window.scamType?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(6.dp))
                    Text("รูปแบบ: $it", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(20.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.14f)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("ถ้ามีคนบอกให้โอนเงิน", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Bullet("ตำรวจ ศาล ธนาคาร หรือหน่วยงานรัฐ ไม่เคยให้โอนเงินเพื่อ \"ตรวจสอบบัญชี\"")
                    Bullet("อย่าโอนไปบัญชีที่คนในสายบอก แม้จะอ้างว่าเป็นบัญชีปลอดภัย")
                    Bullet("ถ้ายังคุยสายอยู่ วางสายก่อน แล้วโทรถาม$name")
                }
                Spacer(Modifier.height(16.dp))
            }

            val big = Modifier.fillMaxWidth().heightIn(min = 64.dp)
            Button(onClick = onLeave, modifier = big, shape = RoundedCornerShape(32.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = accent)) {
                Text("ไม่โอนแล้ว ออกจากแอปธนาคาร", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            if (caregiverPhone.isNotBlank()) {
                GhostButton(Icons.Rounded.Call, "โทรถาม $name ก่อน", onCallCaregiver)
                Spacer(Modifier.height(10.dp))
            }
            GhostButton(Icons.Rounded.SupportAgent, "โทรสายด่วน 1441", onHotline)
            TextButton(onClick = onContinue, enabled = hold == 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (hold > 0) "ฉันตรวจแล้ว จะโอนต่อ ($hold)" else "ฉันตรวจแล้ว จะโอนต่อ",
                    style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = if (hold > 0) 0.5f else 1f))
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row {
        Text("•", style = MaterialTheme.typography.bodyLarge, color = Color.White)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.92f))
    }
}

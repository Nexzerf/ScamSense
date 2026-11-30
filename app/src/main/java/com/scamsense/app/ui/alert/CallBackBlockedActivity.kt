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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.scamsense.app.calls.CallBackGuard
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.app.util.Intents
import com.scamsense.core.engine.PhoneAnalyzer
import kotlinx.coroutines.delay

/** Shown when OnTumMai stopped the user calling a scam number back. */
class CallBackBlockedActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val number = intent.getStringExtra(EXTRA_NUMBER).orEmpty()
        val settingsFlow = (application as ScamSenseApplication).container.settingsRepository.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle()
            ScamSenseTheme(darkTheme = true, textScale = settings.textScale.factor) {
                CallBackBlockedContent(
                    number = number,
                    caregiverName = settings.caregiverName,
                    caregiverPhone = settings.caregiverPhone,
                    onClose = ::finish,
                    onCallCaregiver = { Intents.dial(this, settings.caregiverPhone); finish() },
                    onHotline = { Intents.dial(this, Intents.AOC_HOTLINE); finish() },
                    onCallAnyway = {
                        // Let this number through for a short while, then hand it back to the dialer.
                        CallBackGuard.allowOnce(this, number)
                        Intents.dial(this, number)
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_NUMBER = "number"
        fun intent(context: Context, number: String): Intent = Intent(context, CallBackBlockedActivity::class.java)
            .putExtra(EXTRA_NUMBER, number)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

@Composable
fun CallBackBlockedContent(
    number: String,
    caregiverName: String,
    caregiverPhone: String,
    onClose: () -> Unit,
    onCallCaregiver: () -> Unit,
    onHotline: () -> Unit,
    onCallAnyway: () -> Unit,
    holdSeconds: Int = 10,
) {
    var hold by remember { mutableIntStateOf(holdSeconds) }
    LaunchedEffect(Unit) { while (hold > 0) { delay(1_000); hold-- } }
    val shown = PhoneAnalyzer.classify(number).display.ifBlank { number }
    val name = caregiverName.ifBlank { "ลูกหลาน" }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(AlertRed, AlertRedDeep)))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text("OnTumMai", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(vertical = 12.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PulseIcon(Icons.Rounded.PhoneDisabled, pulse = true)
                Spacer(Modifier.height(22.dp))
                Text("หยุด! ไม่ต้องโทรกลับ", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    color = Color.White, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive })
                Spacer(Modifier.height(10.dp))
                Text("เบอร์ $shown คือมิจฉาชีพ OnTumMai ยกเลิกการโทรให้แล้ว",
                    style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.92f), textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.14f)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("มิจฉาชีพมักวางสาย แล้วรอให้เราโทรกลับไปเอง", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                    Text("ถ้าเขาอ้างเป็นธนาคารหรือหน่วยงาน ให้โทรเบอร์ทางการที่หลังบัตรหรือบนเว็บไซต์เอง",
                        style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.92f))
                }
                Spacer(Modifier.height(16.dp))
            }
            val big = Modifier.fillMaxWidth().heightIn(min = 64.dp)
            Button(onClick = onClose, modifier = big, shape = RoundedCornerShape(32.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = AlertRed)) {
                Text("ไม่โทรแล้ว", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            if (caregiverPhone.isNotBlank()) {
                GhostButton(Icons.Rounded.Call, "โทรถาม $name แทน", onCallCaregiver)
                Spacer(Modifier.height(10.dp))
            }
            GhostButton(Icons.Rounded.SupportAgent, "โทรสายด่วน 1441", onHotline)
            TextButton(onClick = onCallAnyway, enabled = hold == 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (hold > 0) "ฉันแน่ใจ จะโทรเบอร์นี้ ($hold)" else "ฉันแน่ใจ จะโทรเบอร์นี้",
                    style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = if (hold > 0) 0.5f else 1f))
            }
        }
    }
}

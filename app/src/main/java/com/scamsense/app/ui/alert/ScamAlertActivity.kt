package com.scamsense.app.ui.alert

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.livecall.LiveCallService
import com.scamsense.app.livecall.CaregiverAlert
import com.scamsense.app.livecall.ScamAlert
import com.scamsense.app.livecall.ScamAlert.CaregiverStatus
import com.scamsense.app.livecall.ScamAlert.Phase
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.app.util.Intents
import kotlinx.coroutines.delay

/**
 * Full-screen red warning that appears over the in-call screen (and the lock screen)
 * the moment a call matches a scam script: one message, one big button.
 */
class ScamAlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val settingsFlow = (application as ScamSenseApplication).container.settingsRepository.settings

        setContent {
            val alert by ScamAlert.state.collectAsStateWithLifecycle()
            val settings by settingsFlow.collectAsStateWithLifecycle()
            LaunchedEffect(alert == null) { if (alert == null) finish() }
            val s = alert ?: return@setContent
            ScamSenseTheme(darkTheme = true, textScale = settings.textScale.factor) {
                ScamAlertContent(
                    s,
                    onHangUp = {
                        if (s.demo) ScamAlert.update { it.copy(phase = Phase.HUNG_UP) } else service(hangUp = true)
                    },
                    onKeepTalking = {
                        if (s.demo) ScamAlert.update { it.copy(phase = Phase.WARNING) } else service(hangUp = false)
                    },
                    onCountdownDone = { if (s.demo) ScamAlert.update { it.copy(phase = Phase.HUNG_UP) } },
                    onCallCaregiver = { Intents.dial(this, s.caregiverPhone) },
                    onEmailCaregiver = {
                        runCatching { startActivity(CaregiverAlert.emailIntent(s.caregiverEmail, s.message)) }
                    },
                    onHotline = { Intents.dial(this, Intents.AOC_HOTLINE) },
                    onClose = { close(s) },
                )
            }
        }
    }

    @Deprecated("Back closes the warning, like the close button")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        ScamAlert.state.value?.let { close(it) } ?: super.onBackPressed()
    }

    private fun close(s: ScamAlert.State) {
        // While the call is still on, keep the state so the notification can reopen it.
        if (s.callOver || s.demo || s.phase == Phase.HANG_UP_FAILED) ScamAlert.dismiss()
        finish()
    }

    private fun service(hangUp: Boolean) {
        // The listener (and so a real warning) only exists on Android 11+.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val action = if (hangUp) LiveCallService.ACTION_HANG_UP else LiveCallService.ACTION_CANCEL_HANG_UP
        runCatching { startService(Intent(this, LiveCallService::class.java).setAction(action)) }
    }
}

private val AlertRed = Color(0xFFC81E1E)
private val AlertRedDeep = Color(0xFF7F1212)
private val SafeGreen = Color(0xFF0F7A4A)
private val SafeGreenDeep = Color(0xFF0A4A30)

@Composable
fun ScamAlertContent(
    s: ScamAlert.State,
    onHangUp: () -> Unit,
    onKeepTalking: () -> Unit,
    onCountdownDone: () -> Unit,
    onCallCaregiver: () -> Unit,
    onEmailCaregiver: () -> Unit,
    onHotline: () -> Unit,
    onClose: () -> Unit,
) {
    val safe = s.phase == Phase.HUNG_UP || s.phase == Phase.CALL_ENDED
    val bg = if (safe) Brush.verticalGradient(listOf(SafeGreen, SafeGreenDeep)) else Brush.verticalGradient(listOf(AlertRed, AlertRedDeep))
    val accent = if (safe) SafeGreen else AlertRed

    // Countdown to the automatic hang-up.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s.phase, s.hangUpAt) {
        while (s.phase == Phase.COUNTDOWN) {
            now = System.currentTimeMillis()
            if (now >= s.hangUpAt) { onCountdownDone(); break }
            delay(200)
        }
    }
    val secondsLeft = ((s.hangUpAt - now + 999) / 1000).coerceAtLeast(0)

    Box(Modifier.fillMaxSize().background(bg)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ScamSense", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, "ปิด", tint = Color.White)
                }
            }

            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Spacer(Modifier.height(8.dp))
                PulseIcon(if (safe) Icons.Rounded.VerifiedUser else if (s.phase == Phase.HANG_UP_FAILED) Icons.Rounded.CallEnd else Icons.Rounded.GppMaybe, pulse = !safe)
                Spacer(Modifier.height(24.dp))
                AnimatedContent(s.phase, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "title") { p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            when (p) {
                                Phase.WARNING, Phase.COUNTDOWN -> "หยุด! สายนี้คือมิจฉาชีพ"
                                Phase.HUNG_UP -> "วางสายให้แล้ว"
                                Phase.HANG_UP_FAILED -> "กดวางสายเองเลย"
                                Phase.CALL_ENDED -> "สายจบแล้ว"
                            },
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive },
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            when (p) {
                                Phase.WARNING, Phase.COUNTDOWN -> "อย่าโอนเงิน อย่าบอกรหัส OTP เลขบัญชี หรือเลขบัตรประชาชน"
                                Phase.HUNG_UP, Phase.CALL_ENDED -> "คุณปลอดภัยแล้ว อย่าโทรกลับเบอร์นี้ และอย่าทำตามที่เขาบอก"
                                Phase.HANG_UP_FAILED -> "ระบบวางสายให้ไม่ได้ กดปุ่มวางสายสีแดงบนหน้าจอโทรศัพท์ได้เลย"
                            },
                            style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.92f), textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))

                // What was caught
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.14f)).padding(16.dp),
                ) {
                    Text("เบอร์ ${s.caller.ifBlank { "ไม่ทราบเบอร์" }}", style = MaterialTheme.typography.titleMedium, color = Color.White,
                        fontWeight = FontWeight.SemiBold)
                    s.scamType?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f))
                    }
                    if (s.reason.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("ได้ยินว่า: ${s.reason}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                    }
                }

                // Caregiver told?
                caregiverLine(s)?.let { (icon, text) ->
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.14f)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(text, style = MaterialTheme.typography.bodyLarge, color = Color.White,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            // Actions
            val big = Modifier.fillMaxWidth().heightIn(min = 64.dp)
            val white = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = accent)
            when (s.phase) {
                Phase.COUNTDOWN, Phase.WARNING -> {
                    Button(onClick = onHangUp, modifier = big, shape = RoundedCornerShape(32.dp), colors = white) {
                        Icon(Icons.Rounded.CallEnd, null, Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(if (s.phase == Phase.COUNTDOWN) "วางสายเลย ($secondsLeft)" else "วางสายเลย",
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = if (s.phase == Phase.COUNTDOWN) onKeepTalking else onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(if (s.phase == Phase.COUNTDOWN) "ยกเลิก ฉันรู้จักคนนี้" else "ปิดคำเตือน",
                            style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                }
                else -> {
                    if (s.caregiverPhone.isNotBlank()) {
                        Button(onClick = onCallCaregiver, modifier = big, shape = RoundedCornerShape(32.dp), colors = white) {
                            Icon(Icons.Rounded.Call, null, Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("โทรหา ${s.caregiverName.ifBlank { "ลูกหลาน" }}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (s.caregiverEmail.isNotBlank()) {
                        GhostButton(Icons.Rounded.Mail, "ส่งอีเมลแจ้ง ${s.caregiverName.ifBlank { "ลูกหลาน" }}", onEmailCaregiver)
                        Spacer(Modifier.height(10.dp))
                    }
                    GhostButton(Icons.Rounded.SupportAgent, "โทรสายด่วน 1441", onHotline)
                    TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text("ปิด", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                }
            }
            if (s.demo) {
                Text("ตัวอย่างหน้าจอเตือน (ไม่มีการโทรหรือส่งข้อความจริง)", style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun caregiverLine(s: ScamAlert.State): Pair<ImageVector, String>? {
    val name = s.caregiverName.ifBlank { "ผู้ดูแล" }
    return when (s.sms) {
        CaregiverStatus.SENT -> Icons.Rounded.CheckCircle to "ส่งข้อความแจ้ง $name แล้ว"
        CaregiverStatus.SENDING -> Icons.Rounded.Sms to "กำลังส่งข้อความแจ้ง $name…"
        CaregiverStatus.FAILED -> Icons.Rounded.ErrorOutline to "ส่งข้อความแจ้ง $name ไม่สำเร็จ กดโทรหาแทนได้"
        CaregiverStatus.NO_PERMISSION -> Icons.Rounded.ErrorOutline to "ยังไม่ได้อนุญาตให้ส่งข้อความแจ้ง $name"
        CaregiverStatus.NO_CAREGIVER, CaregiverStatus.OFF -> null
    }
}

@Composable
private fun PulseIcon(icon: ImageVector, pulse: Boolean) {
    val t = rememberInfiniteTransition(label = "pulse")
    val k by t.animateFloat(1f, if (pulse) 1.12f else 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "k")
    Box(Modifier.size(140.dp).scale(k).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(104.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(60.dp))
        }
    }
}

@Composable
private fun GhostButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
    ) {
        Icon(icon, null, Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}

package com.scamsense.app.ui.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val Amber = Color(0xFFB45309)
private val AmberDeep = Color(0xFF6B3006)

/**
 * The full-screen warning used for scam messages and risky links (same look as the call and
 * transfer warnings): what happened, what not to do, one big safe button, family and 1441,
 * and a small "continue anyway" that unlocks after [holdSeconds].
 */
@Composable
internal fun GuardWarningScreen(
    dangerous: Boolean,
    icon: ImageVector,
    title: String,
    lines: List<String>,
    adviceTitle: String,
    advice: List<String>,
    safeLabel: String,
    onSafe: () -> Unit,
    caregiverName: String,
    caregiverPhone: String,
    onCallCaregiver: () -> Unit,
    onHotline: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    continueLabel: String? = null,
    holdSeconds: Int = 0,
    onContinue: () -> Unit = {},
    /** More actions under the advice, inside the scrolling part (the bottom buttons stay put). */
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val accent = if (dangerous) AlertRed else Amber
    val bg = Brush.verticalGradient(if (dangerous) listOf(AlertRed, AlertRedDeep) else listOf(Amber, AmberDeep))
    var hold by remember { mutableIntStateOf(holdSeconds) }
    LaunchedEffect(Unit) { while (hold > 0) { delay(1_000); hold-- } }
    val name = caregiverName.ifBlank { "ลูกหลาน" }

    Box(Modifier.fillMaxSize().background(bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text("OnTumMai", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(vertical = 12.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PulseIcon(icon, pulse = dangerous)
                Spacer(Modifier.height(22.dp))
                Text(
                    title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive },
                )
                for (l in lines) {
                    Spacer(Modifier.height(8.dp))
                    Text(l, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.92f), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(20.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.14f)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(adviceTitle, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    for (a in advice) {
                        Row {
                            Text("•", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text(a.replace("{name}", name), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.92f))
                        }
                    }
                }
                if (extra != null) {
                    Spacer(Modifier.height(14.dp))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = extra)
                }
                Spacer(Modifier.height(16.dp))
            }

            Button(onClick = onSafe, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp), shape = RoundedCornerShape(32.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = accent)) {
                Text(safeLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            if (caregiverPhone.isNotBlank()) {
                GhostButton(Icons.Rounded.Call, "โทรถาม $name", onCallCaregiver)
                Spacer(Modifier.height(10.dp))
            }
            GhostButton(Icons.Rounded.SupportAgent, "โทรสายด่วน 1441", onHotline)
            if (secondaryLabel != null) {
                TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(secondaryLabel, style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
            }
            if (continueLabel != null) {
                TextButton(onClick = onContinue, enabled = hold == 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (hold > 0) "$continueLabel ($hold)" else continueLabel,
                        style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = if (hold > 0) 0.5f else 1f))
                }
            }
        }
    }
}

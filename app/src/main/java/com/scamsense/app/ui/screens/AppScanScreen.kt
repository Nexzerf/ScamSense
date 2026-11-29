package com.scamsense.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.scamsense.app.guard.AppScanner
import com.scamsense.app.guard.RiskyApp
import com.scamsense.app.ui.components.AnalyzingIndicator
import com.scamsense.app.ui.components.BigButton
import com.scamsense.app.ui.components.BigOutlinedButton
import com.scamsense.app.ui.components.GlowHeader
import com.scamsense.app.ui.theme.riskColors
import com.scamsense.app.util.Intents
import com.scamsense.core.engine.RiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Check the apps on this phone": remote-control apps, fake government/bank apps and apps
 * from files that can read the screen or OTPs, each with one-tap remove.
 */
@Composable
fun AppScanScreen(onBack: () -> Unit, resultOverride: AppScanner.Result? = null) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    // Also after coming back from an uninstall.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val scanned by produceState(resultOverride, tick) {
        if (resultOverride != null || tick == 0) return@produceState
        value = null
        value = withContext(Dispatchers.Default) {
            AppScanner.scan(context).also { AppScanner.newlyFound(context, it.risky) }
        }
    }

    Scaffold(
        topBar = { GlowHeader("ตรวจแอปในเครื่อง", onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val r = scanned
            if (r == null) {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    AnalyzingIndicator(label = "กำลังตรวจแอปในเครื่อง…")
                }
            } else {
                Summary(r)
                r.risky.forEach { app ->
                    RiskyAppCard(
                        app,
                        onUninstall = { Intents.openSettings(context, AppScanner.uninstallIntent(app.facts.packageName), AppScanner.appInfoIntent(app.facts.packageName)) },
                        onAccessibility = { Intents.openSettings(context, AppScanner.accessibilitySettings()) },
                        onDeviceAdmin = { Intents.openSettings(context, *AppScanner.deviceAdminSettings()) },
                        onInfo = { Intents.openSettings(context, AppScanner.appInfoIntent(app.facts.packageName)) },
                    )
                }
                Tips()
                BigOutlinedButton("ตรวจอีกครั้ง", icon = Icons.Rounded.Refresh, onClick = { tick++ })
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Summary(r: AppScanner.Result) {
    val level = when {
        r.risky.any { it.dangerous } -> RiskLevel.DANGEROUS
        r.risky.isNotEmpty() -> RiskLevel.SUSPICIOUS
        else -> RiskLevel.SAFE
    }
    val c = riskColors(level)
    Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = c.container)) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(c.main), contentAlignment = Alignment.Center) {
                Icon(if (level == RiskLevel.SAFE) Icons.Rounded.GppGood else Icons.Rounded.GppMaybe, null, tint = c.onMain, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    when (level) {
                        RiskLevel.SAFE -> "ไม่พบแอปเสี่ยง"
                        RiskLevel.DANGEROUS -> "พบแอปอันตราย ${r.risky.count { it.dangerous }} แอป"
                        RiskLevel.SUSPICIOUS -> "พบแอปที่ควรตรวจ ${r.risky.size} แอป"
                    },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = c.onContainer,
                    modifier = Modifier.semantics { heading() },
                )
                Text("ตรวจแล้ว ${r.scanned} แอป เวลา ${SimpleDateFormat("HH:mm", Locale.US).format(Date(r.at))} น.",
                    style = MaterialTheme.typography.bodyMedium, color = c.onContainer.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
private fun RiskyAppCard(app: RiskyApp, onUninstall: () -> Unit, onAccessibility: () -> Unit, onDeviceAdmin: () -> Unit, onInfo: () -> Unit) {
    val context = LocalContext.current
    val c = riskColors(if (app.dangerous) RiskLevel.DANGEROUS else RiskLevel.SUSPICIOUS)
    val icon = remember(app.facts.packageName) {
        runCatching { context.packageManager.getApplicationIcon(app.facts.packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, c.main.copy(alpha = 0.5f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    if (icon != null) Image(icon, null, Modifier.size(40.dp))
                    else Icon(Icons.Rounded.Android, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.facts.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(app.facts.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                androidx.compose.material3.Surface(shape = CircleShape, color = c.container, contentColor = c.onContainer) {
                    Text(if (app.dangerous) "อันตราย" else "ควรตรวจ", Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(10.dp))
            app.reasons.forEach { reason ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = c.main)
                    Spacer(Modifier.width(8.dp))
                    Text(reason, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (app.facts.deviceAdmin) {
                BigOutlinedButton("1. ปิดสิทธิ์ผู้ดูแลอุปกรณ์ก่อน", icon = Icons.Rounded.AdminPanelSettings, onClick = onDeviceAdmin, contentColor = c.main)
                Spacer(Modifier.height(8.dp))
            }
            BigButton(if (app.facts.deviceAdmin) "2. ลบแอปนี้" else "ลบแอปนี้", icon = Icons.Rounded.Delete, onClick = onUninstall,
                containerColor = c.main, contentColor = c.onMain)
            if (app.facts.accessibilityEnabled) {
                Spacer(Modifier.height(8.dp))
                BigOutlinedButton("ปิดการช่วยเหลือพิเศษของแอปนี้", icon = Icons.Rounded.TouchApp, onClick = onAccessibility, contentColor = c.main)
            }
            TextButton(onClick = onInfo, modifier = Modifier.fillMaxWidth()) {
                Text("ดูข้อมูลแอป", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Tips() {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("รู้ไว้", style = MaterialTheme.typography.titleSmall)
            listOf(
                "ธนาคารและหน่วยงานรัฐไม่ส่งลิงก์ให้โหลดแอปทาง SMS หรือ LINE",
                "ถ้ามีคนโทรมาให้ติดตั้งแอป (เช่น AnyDesk) หรือกดเปิด \"การช่วยเหลือพิเศษ\" ให้วางสายทันที",
                "ถ้าเคยกรอกรหัสในแอปที่ลบไป ให้โทรหาธนาคารและเปลี่ยนรหัสทันที",
            ).forEach { t ->
                Row {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

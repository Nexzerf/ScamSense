package com.scamsense.app.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.scamsense.app.data.AppSettings
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.RiskSignal
import com.scamsense.core.engine.SignalCategory
import com.scamsense.app.ui.components.BigButton
import com.scamsense.app.ui.components.BigOutlinedButton
import com.scamsense.app.ui.components.IconRow
import com.scamsense.app.ui.components.enterUp
import com.scamsense.app.ui.components.glowBackdrop
import com.scamsense.app.ui.components.SectionTitle
import com.scamsense.app.ui.theme.label
import com.scamsense.app.ui.theme.riskColors
import com.scamsense.app.util.rememberSpeaker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ResultScreen(
    result: RiskResult,
    settings: AppSettings,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onNotifyCaregiver: () -> Unit,
    onSetupCaregiver: () -> Unit,
    onShare: () -> Unit,
    onCallHotline: () -> Unit,
    onBlockNumber: (String) -> Unit,
    onScammed: () -> Unit = {},
) {
    val colors = riskColors(result.level)
    val haptic = LocalHapticFeedback.current
    val speaker = rememberSpeaker()
    val alreadyBlocked = remember(settings.blockedNumbers, result.extractedPhones) {
        val blocked = settings.blockedNumbers.map { n -> n.filter { it.isDigit() } }.toSet()
        result.extractedPhones.isNotEmpty() && result.extractedPhones.all { p -> p.filter { it.isDigit() } in blocked }
    }
    var blockedNow by remember { mutableStateOf(false) }

    LaunchedEffect(result.analyzedAt) {
        if (result.level == RiskLevel.DANGEROUS) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        // ------------------------------------------------------------- top bar
        com.scamsense.app.ui.components.GlowHeader(
            "ผลการตรวจ" + typeSuffix(result.type), onBack,
            actions = { com.scamsense.app.ui.components.GlassIconButton(Icons.Rounded.Close, "ปิด กลับหน้าหลัก", onDone) },
        )

        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ------------------------------------------------------------- verdict card
            ResultCard(Modifier.enterUp(0)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    com.scamsense.app.ui.components.ArcGauge(result.score, colors.main, "คะแนนความเสี่ยง",
                        modifier = Modifier.semantics { contentDescription = "คะแนนความเสี่ยง ${result.score} จาก 100 ระดับ${result.level.label()}" })
                    Spacer(Modifier.height(10.dp))
                    Surface(shape = CircleShape, color = colors.container, contentColor = colors.onContainer) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(colors.main))
                            Spacer(Modifier.width(8.dp))
                            Text(result.level.label(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() })
                        }
                    }
                    if (!result.shouldBlock) Spacer(Modifier.height(10.dp))
                    if (!result.shouldBlock) Text( // dangerous: the red stop callout below says it instead
                        result.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    result.matchedScamType?.let { type ->
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("ลักษณะ: $type", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            // ------------------------------------------------------------- stop callout
            if (result.shouldBlock) {
                val danger = riskColors(RiskLevel.DANGEROUS)
                Row(
                    Modifier.fillMaxWidth().enterUp(1).clip(RoundedCornerShape(22.dp)).background(danger.container).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(danger.main), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Block, null, tint = danger.onMain, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(blockText(result.type), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = danger.onContainer)
                        Text("อย่าโอนเงิน กดลิงก์ หรือบอกรหัสใด ๆ", style = MaterialTheme.typography.bodySmall, color = danger.onContainer)
                    }
                }
            }

            // ------------------------------------------------------------- actions
            if (result.level != RiskLevel.SAFE) {
                if (settings.hasCaregiver) {
                    BigButton("แจ้งเตือน ${settings.caregiverName.ifBlank { "ผู้ดูแล" }}", onClick = onNotifyCaregiver,
                        icon = Icons.Rounded.Sms, modifier = Modifier.enterUp(2))
                } else {
                    BigButton("ตั้งค่าผู้ดูแล เพื่อส่งคำเตือน", onClick = onSetupCaregiver,
                        icon = Icons.Rounded.PersonSearch, modifier = Modifier.enterUp(2))
                }
            }
            ResultCard(Modifier.enterUp(3), padded = false) {
                val rows = buildList<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, () -> Unit>> {
                    if (result.level != RiskLevel.SAFE) add(Triple(Icons.Rounded.Call, "โทรสายด่วน 1441 (24 ชม.)", onCallHotline))
                    if (result.level != RiskLevel.SAFE) add(Triple(Icons.Rounded.Healing, "โอนเงินไปแล้ว? ทำตามขั้นตอนนี้", onScammed))
                    add(Triple(Icons.Rounded.Share, "ส่งให้ลูกหลานดู", onShare))
                    if (speaker.available) add(Triple(
                        if (speaker.speaking) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                        if (speaker.speaking) "หยุดอ่าน" else "ฟังผลเป็นเสียง",
                    ) { if (speaker.speaking) speaker.stop() else speaker.speak(spokenText(result)) })
                    if (result.type == CheckType.PHONE && result.extractedPhones.isNotEmpty()) {
                        val done = alreadyBlocked || blockedNow
                        add(Triple(Icons.Rounded.Block, if (done) "รายงานเบอร์นี้แล้ว" else "รายงานว่าเบอร์นี้เป็นมิจฉาชีพ") {
                            if (!done) { result.extractedPhones.forEach(onBlockNumber); blockedNow = true }
                        })
                    }
                }
                rows.forEachIndexed { i, (icon, label, action) ->
                    ActionRow(icon, label, action)
                    if (i < rows.lastIndex) androidx.compose.material3.HorizontalDivider(
                        Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // ------------------------------------------------------------- reasons
            Text("ทำไมจึงได้ผลนี้", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
            ResultCard {
                // The strongest few first; the rest on request, so the page stays short.
                val all = result.signals.filter { it.weight > 0 || it.category == SignalCategory.INFO }.take(8)
                var expanded by rememberSaveable(result.analyzedAt) { mutableStateOf(false) }
                val shown = if (expanded) all else all.take(TOP_REASONS)
                shown.forEachIndexed { i, s ->
                    SignalRow(s)
                    if (i < shown.lastIndex) Spacer(Modifier.height(14.dp))
                }
                if (all.size > shown.size) {
                    androidx.compose.material3.TextButton(onClick = { expanded = true }, modifier = Modifier.padding(top = 4.dp)) {
                        Text("ดูเหตุผลอื่นอีก ${all.size - shown.size} ข้อ", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // ------------------------------------------------------------- checked content
            if (result.inputPreview.isNotBlank() || result.extractedUrls.isNotEmpty() || result.extractedPhones.isNotEmpty()) {
                Text("สิ่งที่ตรวจ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                ResultCard {
                    if (result.inputPreview.isNotBlank()) {
                        Text("\"${result.inputPreview}\"", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    result.extractedUrls.forEach { url ->
                        Spacer(Modifier.height(10.dp))
                        // Deliberately plain text: links from a checked message are never clickable.
                        IconRow(Icons.Rounded.Link, colors.main, url, body = if (result.level == RiskLevel.SAFE) null else "ห้ามกดลิงก์นี้")
                    }
                    result.extractedPhones.forEach { p ->
                        Spacer(Modifier.height(10.dp))
                        IconRow(Icons.Rounded.Phone, colors.main, p)
                    }
                }
            }

            // ------------------------------------------------------------- advice
            Text("ควรทำอย่างไรต่อ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
            ResultCard {
                result.advice.forEachIndexed { i, a ->
                    IconRow(Icons.Rounded.CheckCircle, MaterialTheme.colorScheme.primary, a)
                    if (i < result.advice.lastIndex) Spacer(Modifier.height(12.dp))
                }
            }

            BigOutlinedButton("ตรวจรายการอื่น", onClick = onDone)
            Text(
                "ตรวจเมื่อ ${formatTime(result.analyzedAt)} · เป็นการประเมินเบื้องต้น",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
}


@Composable
private fun ResultCard(modifier: Modifier = Modifier, padded: Boolean = true, content: @Composable () -> Unit) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(if (padded) 18.dp else 0.dp)) { content() }
    }
}

/** Settings-style action row: icon in a soft circle, label, chevron. */
@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SignalRow(s: RiskSignal) {
    val level = when {
        s.weight >= 25 -> RiskLevel.DANGEROUS
        s.weight > 0 -> RiskLevel.SUSPICIOUS
        else -> RiskLevel.SAFE
    }
    val tint = if (s.category == SignalCategory.INFO && s.weight <= 0) MaterialTheme.colorScheme.primary else riskColors(level).main
    IconRow(
        icon = iconFor(s.category),
        tint = tint,
        title = s.title,
        body = s.detail,
        trailing = s.evidence?.let { ev ->
            {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(ev, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
    )
}

private fun iconFor(c: SignalCategory): ImageVector = when (c) {
    SignalCategory.SENSITIVE_INFO -> Icons.Rounded.Key
    SignalCategory.URGENCY -> Icons.Rounded.Schedule
    SignalCategory.IMPERSONATION -> Icons.Rounded.PersonSearch
    SignalCategory.MONEY, SignalCategory.TRANSACTION -> Icons.Rounded.Payments
    SignalCategory.THREAT -> Icons.Rounded.Gavel
    SignalCategory.ACTION -> Icons.Rounded.TouchApp
    SignalCategory.REMOTE_ACCESS -> Icons.Rounded.PhonelinkLock
    SignalCategory.SECRECY -> Icons.Rounded.Lock
    SignalCategory.SIMILAR_SCAM -> Icons.Rounded.Warning
    SignalCategory.LINK -> Icons.Rounded.Link
    SignalCategory.PHONE -> Icons.Rounded.Phone
    SignalCategory.CUSTOM -> Icons.Rounded.Block
    SignalCategory.DISGUISE -> Icons.Rounded.VisibilityOff
    SignalCategory.INFO -> Icons.Rounded.Info
}

private fun typeSuffix(t: CheckType) = when (t) {
    CheckType.MESSAGE -> "ข้อความ"
    CheckType.LINK -> "ลิงก์"
    CheckType.PHONE -> "เบอร์โทร"
    CheckType.TRANSACTION -> "การโอนเงิน"
}

private fun spokenText(r: RiskResult): String = buildString {
    append("ผลการตรวจ ${r.level.label()} คะแนนความเสี่ยง ${r.score} จาก 100. ")
    append(r.summary).append(". ")
    r.signals.filter { it.weight > 0 }.take(3).forEach { append(it.title).append(". ") }
    r.advice.take(2).forEach { append(it).append(". ") }
}

private fun formatTime(ms: Long): String =
    SimpleDateFormat("d MMM yyyy HH:mm", Locale("th", "TH")).format(Date(ms))

/** The stop banner names the action to avoid for each kind of check. */
private fun blockText(type: CheckType): String = when (type) {
    CheckType.TRANSACTION -> "หยุด! อย่าเพิ่งโอนเงิน"
    CheckType.PHONE -> "หยุด! อย่าคุยหรือโทรกลับเบอร์นี้"
    CheckType.LINK -> "หยุด! อย่าเปิดลิงก์นี้"
    CheckType.MESSAGE -> "หยุด! อย่าทำตามข้อความนี้"
}

private const val TOP_REASONS = 3

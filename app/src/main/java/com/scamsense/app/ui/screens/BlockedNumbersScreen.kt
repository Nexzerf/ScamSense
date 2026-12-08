package com.scamsense.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.SpeakerNotesOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.scamsense.app.data.AppSettings
import com.scamsense.app.data.BlockList
import com.scamsense.app.data.BlockedCall
import com.scamsense.app.data.BlockedCallLog
import com.scamsense.app.data.BlockedEntry
import com.scamsense.app.data.BlockedSender
import com.scamsense.app.data.blockEntries
import com.scamsense.app.ui.components.BigOutlinedButton
import com.scamsense.app.ui.components.GlowHeader
import com.scamsense.app.ui.components.IconRow
import com.scamsense.core.engine.PhoneAnalyzer
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Every blocked number with when and why it was blocked, the calls OnTumMai stopped, and a
 * careful way to unblock: a plain confirmation first, then "เลิกทำ" for a few seconds, since a
 * slip here lets a scammer ring again.
 */
@Composable
fun BlockedNumbersScreen(
    settings: AppSettings,
    calls: List<BlockedCall>,
    onUnblock: (String) -> Unit,
    onRestore: (BlockedEntry) -> Unit,
    onAdd: (String) -> Unit,
    onClearCalls: () -> Unit,
    onBack: () -> Unit,
    onUnblockSender: (BlockedSender) -> Unit = {},
    onRestoreSender: (BlockedSender) -> Unit = {},
) {
    val entries = remember(settings.blockedNumbers, settings.blockMeta) { settings.blockEntries() }
    var confirmUnblock by remember { mutableStateOf<BlockedEntry?>(null) }
    var confirmSender by remember { mutableStateOf<BlockedSender?>(null) }
    val senders = remember(settings.blockedSenders) { settings.blockedSenders.sortedByDescending { it.addedAt } }
    var adding by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            GlowHeader("เบอร์ที่บล็อก", onBack, actions = {
                if (calls.isNotEmpty()) com.scamsense.app.ui.components.GlassIconButton(Icons.Rounded.DeleteSweep, "ลบประวัติสายที่ถูกบล็อก") { confirmClear = true }
            })
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "เบอร์เหล่านี้โทรเข้าไม่ได้ และโทรกลับหาไม่ได้",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { BigOutlinedButton("เพิ่มเบอร์ที่จะบล็อก", icon = Icons.Rounded.Add, onClick = { adding = true }) }

            item { Heading("รายการบล็อก (${entries.size})") }
            if (entries.isEmpty()) item {
                Text("ยังไม่มี แอปจะเพิ่มให้เมื่อจับมิจฉาชีพได้",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(entries, key = { "n" + BlockList.key(it.number) }) { e ->
                NumberCard(e, BlockedCallLog.countFor(calls, e.number)) { confirmUnblock = e }
            }
            if (settings.blockInternational) item {
                Text("สายต่างประเทศและ +697 / +698 ถูกบล็อกแยกต่างหาก",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (senders.isNotEmpty()) {
                item { Heading("ผู้ส่งข้อความที่บล็อก (${senders.size})") }
                item {
                    Text("ข้อความใหม่จากผู้ส่งเหล่านี้จะถูกซ่อนการแจ้งเตือน ตัวข้อความยังอยู่ในแอปข้อความ",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(senders, key = { "s" + it.key }) { s -> SenderCard(s) { confirmSender = s } }
            }

            item { Heading("สายที่ถูกบล็อก (${calls.size})") }
            if (!settings.saveHistory) item {
                Text("ปิดการเก็บประวัติอยู่ (ยังบล็อกให้ตามปกติ)",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (calls.isEmpty()) item {
                Text("ยังไม่มีสายที่ถูกบล็อก", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(calls.take(SHOWN_CALLS), key = { "c${it.at}${it.number}" }) { c -> CallRow(c) }
            if (calls.size > SHOWN_CALLS) item {
                Text("แสดง $SHOWN_CALLS รายการล่าสุด", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    confirmUnblock?.let { e ->
        val shown = PhoneAnalyzer.classify(e.number).display
        AlertDialog(
            onDismissRequest = { confirmUnblock = null },
            title = { Text("ปลดบล็อก $shown?") },
            text = {
                Text("เบอร์นี้จะโทรเข้ามาหาคุณได้อีก และโทรกลับหาได้ ถ้าไม่แน่ใจว่าเป็นคนที่รู้จักจริง อย่าปลดบล็อก",
                    style = MaterialTheme.typography.bodyLarge)
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnblock = null
                    onUnblock(e.number)
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val r = snackbar.showSnackbar("ปลดบล็อก $shown แล้ว", actionLabel = "เลิกทำ", duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) onRestore(e)
                    }
                }) { Text("ปลดบล็อก", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmUnblock = null }) { Text("ไม่ปลด เก็บไว้") } },
        )
    }

    confirmSender?.let { s ->
        AlertDialog(
            onDismissRequest = { confirmSender = null },
            title = { Text("ปลดบล็อก ${s.name}?") },
            text = {
                Text("ข้อความจากผู้ส่งนี้จะแจ้งเตือนตามปกติอีกครั้ง ถ้าไม่แน่ใจว่าเป็นผู้ส่งที่รู้จักจริง อย่าปลดบล็อก",
                    style = MaterialTheme.typography.bodyLarge)
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSender = null
                    onUnblockSender(s)
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val r = snackbar.showSnackbar("ปลดบล็อก ${s.name} แล้ว", actionLabel = "เลิกทำ", duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) onRestoreSender(s)
                    }
                }) { Text("ปลดบล็อก", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmSender = null }) { Text("ไม่ปลด เก็บไว้") } },
        )
    }

    if (adding) AddNumberDialog(settings, onDismiss = { adding = false }) { n ->
        adding = false
        onAdd(n)
        scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar("บล็อก ${PhoneAnalyzer.classify(n).display} แล้ว") }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("ลบประวัติสายที่ถูกบล็อก?") },
        text = { Text("ลบแค่ประวัติ เบอร์ที่บล็อกไว้ยังบล็อกอยู่เหมือนเดิม") },
        confirmButton = { TextButton(onClick = { confirmClear = false; onClearCalls() }) { Text("ลบ", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("ยกเลิก") } },
    )
}

private const val SHOWN_CALLS = 50

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() })
}

@Composable
private fun NumberCard(e: BlockedEntry, timesCalled: Int, onUnblock: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.scamsense.app.ui.components.IconChip(Icons.Rounded.Block, MaterialTheme.colorScheme.error, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(PhoneAnalyzer.classify(e.number).display, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        e.meta?.let { "บล็อกเมื่อ ${thaiDate(it.addedAt)} · ${it.source.label}" } ?: "บล็อกไว้ก่อนแอปเริ่มบันทึกวันที่",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (timesCalled > 0) Text("แอปกันสายเบอร์นี้ไปแล้ว $timesCalled ครั้ง",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.size(8.dp))
            OutlinedButton(onClick = onUnblock, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                Text("ปลดบล็อก", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SenderCard(s: BlockedSender, onUnblock: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.scamsense.app.ui.components.IconChip(Icons.Rounded.SpeakerNotesOff, MaterialTheme.colorScheme.error, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (s.isPhone) PhoneAnalyzer.classify(s.name).display else s.name,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${s.app} · บล็อกเมื่อ ${thaiDate(s.addedAt)}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (s.hidden > 0) Text("ซ่อนข้อความไปแล้ว ${s.hidden} ครั้ง ล่าสุด ${thaiDate(s.lastHiddenAt)}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.size(8.dp))
            OutlinedButton(onClick = onUnblock, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                Text("ปลดบล็อก", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun CallRow(c: BlockedCall) {
    IconRow(
        icon = if (c.outgoing) Icons.Rounded.PhoneDisabled else Icons.AutoMirrored.Rounded.CallMissed,
        tint = MaterialTheme.colorScheme.error,
        title = if (c.number.any { it.isDigit() }) PhoneAnalyzer.classify(c.number).display else "ไม่แสดงเบอร์",
        body = "${if (c.outgoing) "หยุดการโทรออก" else "บล็อกสายเข้า"} · ${thaiDate(c.at)} ${clock(c.at)} น.\n${c.why}",
    )
}

@Composable
private fun AddNumberDialog(settings: AppSettings, onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("เพิ่มเบอร์ที่จะบล็อก") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it in "+- " }.take(20); error = null },
                    label = { Text("เบอร์โทร") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val e = BlockList.addError(text, settings)
                if (e != null) error = e else onAdd(text.trim())
            }) { Text("บล็อก") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ยกเลิก") } },
    )
}

/** "3 ธ.ค. 2569" (Thai month, Buddhist year), whatever the phone's calendar setting. */
internal fun thaiDate(ms: Long): String {
    // Gregorian on purpose: on a phone set to the Thai calendar getInstance() is already BE.
    val c = java.util.GregorianCalendar().apply { timeInMillis = ms }
    val months = arrayOf("ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.", "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.")
    return "${c.get(Calendar.DAY_OF_MONTH)} ${months[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR) + 543}"
}

private fun clock(ms: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))

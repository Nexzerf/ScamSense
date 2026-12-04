package com.scamsense.app.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.scamsense.app.ai.MessageAi
import com.scamsense.app.data.AppSettings
import com.scamsense.app.ui.components.BigOutlinedButton

/**
 * Settings rows for the optional AI checker (a ~164 MB model downloaded once).
 * Kept short: one switch with its state, test / delete, or one download button.
 * The licence credit lives under Settings → About.
 * [supportedOverride] is for screenshots and tests (the emulator has no ARM runtime).
 */
@Composable
fun MessageAiRows(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    downloadProgress: Float?,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    installed: Boolean,
    /** Only the older model (messages only) is here; offer the one that also listens to calls. */
    updateAvailable: Boolean = false,
    status: MessageAi.Status = MessageAi.Status.NotLoaded,
    testing: Boolean = false,
    onTest: () -> Unit = {},
    supportedOverride: Boolean? = null,
) {
    val context = LocalContext.current
    val supported = supportedOverride ?: remember { MessageAi.isSupported }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    when {
        !supported -> StatusRow(Icons.Rounded.AutoAwesome, "AI ตรวจข้อความ", false, "เครื่องนี้ไม่รองรับ")

        downloadProgress != null -> {
            LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)))
            Text("กำลังดาวน์โหลด ${(downloadProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp))
        }

        installed -> {
            val failed = status as? MessageAi.Status.Failed
            ToggleRow(
                "ใช้ AI ช่วยตรวจข้อความ",
                when {
                    !settings.messageAi -> "ปิดอยู่"
                    testing -> "กำลังทดสอบ…"
                    failed != null -> failed.reason
                    status is MessageAi.Status.Ready -> "พร้อมใช้งาน"
                    else -> "ติดตั้งแล้ว"
                },
                settings.messageAi,
            ) { v -> onUpdate { it.copy(messageAi = v) } }
            Row {
                if (settings.messageAi) {
                    TextButton(onClick = onTest, enabled = !testing) {
                        Text(if (failed != null) "ลองอีกครั้ง" else "ทดสอบ", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { confirmDelete = true }) {
                    Text("ลบ (${MessageAi.sizeBytes(context) / 1_000_000} MB)", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (updateAvailable) {
                Text("รุ่นใหม่ช่วยฟังบทสนทนาระหว่างโทรด้วย",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                BigOutlinedButton("อัปเดต AI (${MessageAi.TOTAL_MB} MB)", icon = Icons.Rounded.Download, onClick = onDownload)
            }
        }

        else -> {
            Text("จับ SMS และสายหลอกลวงได้แม่นขึ้น ทำงานในเครื่อง ไม่ส่งข้อมูลออกไป",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            BigOutlinedButton("ดาวน์โหลด (${MessageAi.TOTAL_MB} MB)", icon = Icons.Rounded.Download, onClick = onDownload)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("ลบ AI ตรวจข้อความ?") },
            text = { Text("แอปยังตรวจข้อความได้ตามปกติ และดาวน์โหลดใหม่ได้ทุกเมื่อ") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("ลบ") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("ไม่ลบ") } },
        )
    }
}

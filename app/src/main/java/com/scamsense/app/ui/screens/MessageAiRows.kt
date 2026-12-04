package com.scamsense.app.ui.screens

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
 * Settings rows: the optional AI message checker (a ~106 MB model downloaded once).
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
    status: MessageAi.Status = MessageAi.Status.NotLoaded,
    testing: Boolean = false,
    onTest: () -> Unit = {},
    supportedOverride: Boolean? = null,
) {
    val context = LocalContext.current
    val supported = supportedOverride ?: remember { MessageAi.isSupported }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Text(
        "ระบบ AI ภาษาไทยที่เรียนรู้จาก SMS หลอกลวงจริง ช่วยจับข้อความที่ไม่มีคำอันตรายชัดเจน " +
            "เช่น \"โปรห้ามพลาด กดเลย\" พร้อมลิงก์ ทำงานในเครื่อง ไม่ส่งข้อความออกไปไหน",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        "ทดสอบกับ SMS จริง: จับข้อความหลอกลวงได้ราว 7 ใน 10 (ถ้าไม่มี AI ราว 4 ใน 10) " +
            "แต่เตือนข้อความปกติผิดเพิ่มขึ้นเล็กน้อย",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    when {
        !supported -> StatusRow(Icons.Rounded.AutoAwesome, "ตรวจด้วย AI", false, "เครื่องนี้ไม่รองรับ (ต้องเป็นมือถือ ARM)")
        installed -> {
            StatusRow(Icons.Rounded.AutoAwesome, "ตรวจด้วย AI", settings.messageAi,
                "ติดตั้งแล้ว (${MessageAi.sizeBytes(context) / 1_000_000} MB)" + if (settings.messageAi) " ใช้งานอยู่" else " ปิดอยู่")
            Spacer(Modifier.height(8.dp))
            ToggleRow("ใช้ AI ช่วยตรวจข้อความ", "ใช้ทั้งตอนตรวจเองและตรวจ SMS/แชทอัตโนมัติ", settings.messageAi) { v ->
                onUpdate { it.copy(messageAi = v) }
            }
            Spacer(Modifier.height(8.dp))
            when (status) {
                is MessageAi.Status.Ready -> Text(
                    "ทำงานปกติ · ทดสอบแล้ว ข้อความตัวอย่างได้คะแนน ${(status.probe * 100).toInt()}% " +
                        "(เปิดใช้ ${"%.1f".format(status.loadMs / 1000.0)} วินาที)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                )
                is MessageAi.Status.Failed -> Text(
                    status.reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                )
                MessageAi.Status.NotLoaded -> Text(
                    "ยังไม่ได้เปิด AI ในรอบนี้ (เปิดเองเมื่อตรวจข้อความครั้งแรก)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (testing) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                Text("กำลังทดสอบ AI…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            } else {
                BigOutlinedButton(
                    if (status is MessageAi.Status.Failed) "ลองเปิด AI อีกครั้ง" else "ทดสอบ AI",
                    icon = Icons.Rounded.AutoAwesome, onClick = onTest,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "ลองเองได้: วางข้อความนี้ในหน้าตรวจข้อความ ถ้า AI ทำงาน ผลจะขึ้น \"น่าสงสัย\" " +
                    "(ถ้าปิด AI จะขึ้นว่าปลอดภัย)\n\"${MessageAi.PROBE}\"",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { confirmDelete = true }) {
                Text("ลบโมเดล AI เพื่อคืนพื้นที่", style = MaterialTheme.typography.labelLarge)
            }
        }
        downloadProgress != null -> {
            LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)))
            Text("กำลังดาวน์โหลด ${(downloadProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp))
        }
        else -> BigOutlinedButton("ดาวน์โหลด AI ตรวจข้อความ (~${MessageAi.TOTAL_MB} MB, ใช้ Wi-Fi)", icon = Icons.Rounded.Download, onClick = onDownload)
    }
    Spacer(Modifier.height(8.dp))
    Text(MessageAi.CREDIT, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("ลบโมเดล AI?") },
            text = { Text("แอปยังตรวจข้อความด้วยกฎคำอันตรายได้ตามปกติ และดาวน์โหลด AI ใหม่ได้ทุกเมื่อ") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("ลบ") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("ไม่ลบ") } },
        )
    }
}

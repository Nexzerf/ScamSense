package com.scamsense.app.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.scamsense.app.data.AppSettings
import com.scamsense.app.guard.MessageWatchService
import com.scamsense.app.guard.AppScanner
import com.scamsense.app.ui.components.BigOutlinedButton
import com.scamsense.app.util.Intents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings rows: check incoming SMS / LINE messages automatically. */
@Composable
fun MessageGuardRows(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    accessOverride: Boolean? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val access = accessOverride ?: remember(tick) { MessageWatchService.isEnabled(context) }

    ToggleRow(
        "ตรวจ SMS และข้อความแชทให้อัตโนมัติ",
        "SMS, LINE, Messenger, WhatsApp — ตรวจในเครื่อง ไม่ส่งข้อความออกไปไหน",
        settings.messageGuard,
    ) { v -> onUpdate { it.copy(messageGuard = v) } }
    if (settings.messageGuard) {
        Spacer(Modifier.size(12.dp))
        StatusRow(Icons.Rounded.MarkChatRead, "อ่านการแจ้งเตือนข้อความ", access,
            if (access) "อนุญาตแล้ว — ข้อความอันตรายจะขึ้นเตือนทันที" else "จำเป็น: เพื่อเห็นข้อความที่เข้ามา")
        if (!access) {
            Spacer(Modifier.size(10.dp))
            BigOutlinedButton("อนุญาต", icon = Icons.Rounded.MarkChatRead, onClick = {
                scope.launch {
                    val done = withContext(Dispatchers.IO) { MessageWatchService.grant(context) }
                    if (done) tick++ else Intents.openSettings(context, *MessageWatchService.settingsIntents(context))
                }
            })
            Text("ถ้าขึ้นว่า \"การตั้งค่าที่จำกัด\" ให้เปิดข้อมูลแอป ScamSense แตะ ⋮ มุมขวาบน แล้วเลือก \"อนุญาตการตั้งค่าที่จำกัด\" ก่อน",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
            TextButton(onClick = { Intents.openSettings(context, AppScanner.appInfoIntent(context.packageName)) }) {
                Text("เปิดข้อมูลแอป ScamSense", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

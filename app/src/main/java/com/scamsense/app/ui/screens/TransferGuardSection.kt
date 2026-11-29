package com.scamsense.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AppSettingsAlt
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.scamsense.app.data.AppSettings
import com.scamsense.app.guard.RiskWindows
import com.scamsense.app.guard.TransferGuard
import com.scamsense.app.guard.TransferGuardService
import com.scamsense.app.livecall.ScamAlert
import com.scamsense.app.livecall.adb.BuiltInShell
import com.scamsense.app.ui.components.BigOutlinedButton
import com.scamsense.app.util.Intents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Call Guard card: "stop before you transfer" (bank app opened right after a scam-like call). */
@Composable
fun TransferGuardSection(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    refresh: Int,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    usageAccessOverride: Boolean? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    // Coming back from Settings: re-check the permissions.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val usage = usageAccessOverride ?: remember(refresh, tick) { TransferGuard.hasUsageAccess(context) }
    val overlay = remember(refresh, tick) { ScamAlert.canShowOnTop(context) }
    val window = remember(refresh, tick) { RiskWindows.current(context) }
    LaunchedEffect(usage, settings.transferGuard) { if (usage) TransferGuard.resumeIfNeeded(context, settings.transferGuard) }

    Column(modifier) {
        Text("เตือนก่อนโอนเงิน", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        GuardCard {
            ToggleRow(
                "เตือนเมื่อเปิดแอปธนาคารหลังสายน่าสงสัย",
                "ภายใน 30 นาที จะขึ้นเตือนเต็มจอและแจ้งผู้ดูแล",
                settings.transferGuard,
            ) { v -> onUpdate { it.copy(transferGuard = v) } }
            if (settings.transferGuard) {
                Spacer(Modifier.size(12.dp))
                StatusRow(Icons.Rounded.AppSettingsAlt, "รู้ว่าเปิดแอปใดอยู่", usage,
                    if (usage) "อนุญาตแล้ว" else "จำเป็น: เพื่อรู้ว่ากำลังเปิดแอปธนาคาร")
                if (!usage) {
                    Spacer(Modifier.size(10.dp))
                    BigOutlinedButton("อนุญาต", icon = Icons.Rounded.AppSettingsAlt, onClick = {
                        scope.launch {
                            val done = withContext(Dispatchers.IO) { TransferGuard.grantUsageAccess(context) }
                            if (done) onRefresh() else Intents.openSettings(context, *TransferGuard.usageAccessSettings(context))
                        }
                    })
                    Text("ในหน้าตั้งค่า เลือก ScamSense แล้วเปิด \"อนุญาตการเข้าถึงการใช้งาน\"",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.size(12.dp))
                StatusRow(Icons.Rounded.Fullscreen, "เตือนเต็มจอทับแอปธนาคาร", overlay,
                    if (overlay) "อนุญาตแล้ว" else "แนะนำ: ไม่งั้นจะเป็นแค่การแจ้งเตือน")
                if (!overlay) {
                    Spacer(Modifier.size(10.dp))
                    BigOutlinedButton("อนุญาตให้แสดงทับแอปอื่น", icon = Icons.Rounded.Fullscreen, onClick = {
                        scope.launch {
                            val done = BuiltInShell.isPaired(context) && withContext(Dispatchers.IO) { BuiltInShell.grantOverlay(context) }
                            if (done) onRefresh() else Intents.openSettings(
                                context,
                                android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.fromParts("package", context.packageName, null)),
                            )
                        }
                    })
                }
                if (window != null) {
                    Spacer(Modifier.size(12.dp))
                    StatusRow(Icons.Rounded.MoneyOff, "กำลังเฝ้าระวังอยู่", true,
                        "ถึง ${SimpleDateFormat("HH:mm", Locale.US).format(Date(window.until))} น. หลัง${window.source.label}")
                    TextButton(onClick = { TransferGuardService.stop(context); RiskWindows.close(context); onRefresh() }) {
                        Text("หยุดเฝ้าระวังตอนนี้", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

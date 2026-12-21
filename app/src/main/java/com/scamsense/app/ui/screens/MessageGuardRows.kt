package com.scamsense.app.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.scamsense.app.guard.ChatScreenService
import com.scamsense.app.guard.MessageWatchService
import com.scamsense.app.guard.AppScanner
import com.scamsense.app.guard.LinkGuard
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
    linkGuardOverride: Boolean? = null,
    screenOverride: Boolean? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val access = accessOverride ?: remember(tick) { MessageWatchService.isEnabled(context) }

    val screen = screenOverride ?: remember(tick) { ChatScreenService.isEnabled(context) }

    ToggleRow(
        "ตรวจ SMS และข้อความแชทให้อัตโนมัติ",
        "SMS, LINE, Messenger, Telegram, WhatsApp, Facebook และแอปแชทอื่น",
        settings.messageGuard,
    ) { v -> onUpdate { it.copy(messageGuard = v) } }
    if (settings.messageGuard) {
        Spacer(Modifier.size(12.dp))
        StatusRow(Icons.Rounded.MarkChatRead, "อ่านการแจ้งเตือนข้อความ", access,
            if (access) "อนุญาตแล้ว" else "จำเป็น")
        if (!access) {
            Spacer(Modifier.size(10.dp))
            BigOutlinedButton("อนุญาต", icon = Icons.Rounded.MarkChatRead, onClick = {
                scope.launch {
                    val done = withContext(Dispatchers.IO) { MessageWatchService.grant(context) }
                    if (done) tick++ else Intents.openSettings(context, *MessageWatchService.settingsIntents(context))
                }
            })
            Text("ถ้าขึ้น \"การตั้งค่าที่จำกัด\": เปิดข้อมูลแอป → ⋮ → \"อนุญาตการตั้งค่าที่จำกัด\"",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
            TextButton(onClick = { Intents.openSettings(context, AppScanner.appInfoIntent(context.packageName)) }) {
                Text("เปิดข้อมูลแอป OnTumMai", style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.size(12.dp))
        StatusRow(Icons.Rounded.Forum, "อ่านข้อความบนหน้าจอแชท", screen,
            if (screen) "เปิดอยู่ ตรวจข้อความในห้องแชทที่เปิดอยู่ด้วย" else "แนะนำ จับข้อความที่ไม่มีการแจ้งเตือน")
        if (!screen) {
            Spacer(Modifier.size(10.dp))
            BigOutlinedButton("เปิดการอ่านหน้าจอแชท", icon = Icons.Rounded.Forum, onClick = {
                scope.launch {
                    val done = withContext(Dispatchers.IO) { ChatScreenService.grant(context) }
                    if (done) tick++ else Intents.openSettings(context, ChatScreenService.settingsIntent())
                }
            })
            Text("ใน \"การช่วยเหลือพิเศษ\" เลือก \"OnTumMai ตรวจข้อความในแชท\" แล้วเปิด " +
                "อ่านเฉพาะแอปแชท (LINE, Messenger, Telegram, WhatsApp ฯลฯ) ตรวจในเครื่อง ไม่เก็บและไม่ส่งข้อความ " +
                "ถ้าขึ้น \"การตั้งค่าที่จำกัด\": เปิดข้อมูลแอป → ⋮ → \"อนุญาตการตั้งค่าที่จำกัด\"",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.size(12.dp))
        ToggleRow(
            "ตรวจลิงก์ออนไลน์ด้วย",
            "ส่งเฉพาะลิงก์ (ตัดส่วนหลัง ? ออก) ไปตรวจกับรายการเว็บอันตรายของ Google และ URLhaus กับอายุโดเมน ไม่ส่งข้อความ",
            settings.onlineLinkCheck,
        ) { v -> onUpdate { it.copy(onlineLinkCheck = v) } }
        Spacer(Modifier.size(12.dp))
        ToggleRow(
            "ข้อความอันตราย: เตือนเต็มจอ",
            "และซ่อนการแจ้งเตือนของข้อความนั้น ไม่ให้เผลอกดลิงก์",
            settings.strictMessageGuard,
        ) { v -> onUpdate { it.copy(strictMessageGuard = v) } }
    }
    Spacer(Modifier.size(12.dp))
    LinkGuardRows(linkGuardOverride)
}

/**
 * "Check every link before it opens": OnTumMai becomes the default link opener; safe links go
 * on to the browser in use, risky ones are stopped full screen.
 */
@Composable
private fun LinkGuardRows(activeOverride: Boolean?) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val active = activeOverride ?: remember(tick) { LinkGuard.isActive(context) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        LinkGuard.disableIfNotDefault(context); tick++
    }
    StatusRow(Icons.Rounded.Link, "ตรวจลิงก์ก่อนเปิด", active,
        if (active) "เปิดอยู่ ทุกลิงก์ที่กดจะถูกตรวจก่อน" else "แนะนำ กันเผลอกดลิงก์มิจฉาชีพ")
    if (!active) {
        Spacer(Modifier.size(10.dp))
        BigOutlinedButton("เปิดการตรวจลิงก์", icon = Icons.Rounded.Link, onClick = {
            val i = LinkGuard.prepare(context)
            if (runCatching { ask.launch(i) }.isFailure) Intents.openSettings(context, LinkGuard.defaultAppsSettings())
        })
        Text("เลือก \"OnTumMai\" เป็นแอปเบราว์เซอร์เริ่มต้น ลิงก์ที่ปลอดภัยจะเปิดในเบราว์เซอร์เดิมทันที " +
            "ลิงก์อันตรายหรือลิงก์จากข้อความหลอกลวงจะถูกหยุดพร้อมจอเตือน",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp))
    } else {
        InAppBrowserSteps()
        TextButton(onClick = { Intents.openSettings(context, LinkGuard.defaultAppsSettings()) }) {
            Text("ปิดการตรวจลิงก์ (เลือกเบราว์เซอร์อื่นเป็นค่าเริ่มต้น)", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * LINE and Telegram open links in their own browser, past the link opener: how to send them to the
 * phone's browser (OnTumMai) instead. Messenger has no such setting; its chats are read on screen.
 */
@Composable
private fun InAppBrowserSteps() {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) {
        Text(if (open) "ซ่อนวิธีตั้งค่า LINE และ Telegram" else "ให้ลิงก์ใน LINE และ Telegram ผ่าน OnTumMai ด้วย",
            style = MaterialTheme.typography.labelLarge)
    }
    if (open) {
        Text(IN_APP_BROWSER_STEPS, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

/** Shown in settings; kept here so a test can check it names both apps. */
internal const val IN_APP_BROWSER_STEPS =
    "LINE และ Telegram เปิดลิงก์ในเบราว์เซอร์ของตัวเอง ลิงก์จึงไม่ผ่านการตรวจ ให้ตั้งค่าแบบนี้หนึ่งครั้ง\n\n" +
    "LINE: หน้าหลัก → ⚙ ตั้งค่า → LINE Labs → เปิด \"เปิดลิงก์ในเบราว์เซอร์เริ่มต้น\"\n\n" +
    "Telegram: ☰ → การตั้งค่า → การตั้งค่าแชท → ปิด \"เบราว์เซอร์ในแอป\" (In-App Browser)\n\n" +
    "Messenger ไม่มีตัวเลือกนี้ ให้เปิด \"อ่านข้อความบนหน้าจอแชท\" ด้านบนแทน OnTumMai จะเห็นลิงก์ในแชทก่อนกด"

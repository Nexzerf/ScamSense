package com.scamsense.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Link
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.scamsense.app.data.AppSettings
import com.scamsense.app.livecall.LiveSelfTest
import com.scamsense.app.livecall.ShizukuGate
import kotlinx.coroutines.launch
import com.scamsense.app.livecall.WhisperModel
import com.scamsense.app.livecall.WhisperModels
import com.scamsense.app.livecall.WhisperNative
import com.scamsense.app.ui.components.BigButton
import com.scamsense.app.ui.components.BigOutlinedButton
import com.scamsense.app.ui.components.SectionTitle
import com.scamsense.app.ui.components.enterUp
import com.scamsense.app.ui.theme.riskColors
import com.scamsense.core.engine.RiskLevel

/** Readiness of each prerequisite; separated from Android calls so previews/tests can pass it in. */
data class LiveGuardState(
    val supported: Boolean,
    val shizuku: ShizukuGate.Status,
    val phonePermission: Boolean,
    val modelInstalled: Boolean,
    val nativeAvailable: Boolean,
    /** Exempt from battery optimisation: Android 12+ then lets the listener start by itself. */
    val backgroundAllowed: Boolean = true,
    /** Built-in mode: OnTumMai paired with Wireless debugging itself (no Shizuku app). */
    val builtInPaired: Boolean = false,
    /** Built-in mode can switch Wireless debugging back on by itself (after reboots). */
    val autoEnable: Boolean = false,
    /** "Display over other apps": the scam warning can open over the call screen. */
    val overlayAllowed: Boolean = true,
    /** The long-lived shell helper is running: calls need no reconnecting until a reboot. */
    val helperRunning: Boolean = false,
) {
    val shellReady get() = builtInPaired || shizuku == ShizukuGate.Status.READY
    val ready get() = supported && shellReady && phonePermission && modelInstalled && nativeAvailable
}

@Composable
fun rememberLiveGuardState(settings: AppSettings, refreshKey: Any?): LiveGuardState {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    // The helper answers over TCP: never ask it on the main thread (Android throws
    // NetworkOnMainThreadException, which made a running helper look "not running").
    val helperRunning by androidx.compose.runtime.produceState(false, tick, refreshKey) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.scamsense.app.livecall.HelperClient.isRunning(context) }.getOrDefault(false)
        }
    }
    return remember(tick, refreshKey, settings.liveModel, helperRunning) {
        LiveGuardState(
            supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            shizuku = ShizukuGate.status(context),
            phonePermission = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED,
            modelInstalled = WhisperModels.isInstalled(context, WhisperModel.byId(settings.liveModel)),
            nativeAvailable = com.scamsense.app.livecall.SpeechEngines.isAvailable(WhisperModel.byId(settings.liveModel)),
            backgroundAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
                com.scamsense.app.livecall.LiveCallService.isBackgroundStartAllowed(context),
            builtInPaired = com.scamsense.app.livecall.adb.BuiltInShell.isPaired(context),
            autoEnable = com.scamsense.app.livecall.adb.BuiltInShell.canToggleWirelessDebugging(context),
            overlayAllowed = com.scamsense.app.livecall.ScamAlert.canShowOnTop(context),
            helperRunning = helperRunning,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveGuardSection(
    settings: AppSettings,
    state: LiveGuardState,
    downloadProgress: Float?,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onDownloadModel: (WhisperModel) -> Unit,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val phoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onRefresh() }

    com.scamsense.app.ui.components.StepHeader(if (com.scamsense.app.Features.AI_CALL_ASSISTANT) 3 else 2, "ฟังระหว่างคุย", done = settings.liveGuardEnabled && state.ready,
        modifier = Modifier.enterUp(5))
    Card(
        modifier = Modifier.enterUp(5),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(
                "ฟังเสียงปลายสายของเบอร์แปลก แล้วเตือนหรือวางสายให้ ไม่บันทึกเสียง",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (!state.supported) {
                Spacer(Modifier.height(10.dp))
                Text("ต้องใช้ Android 11 ขึ้นไป", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                return@Column
            }
            Spacer(Modifier.height(14.dp))

            // ---- connection to the shell (built-in pairing first, Shizuku as an alternative)
            BuiltInPairing(state, onRefresh)
            if (!state.builtInPaired) {
                var showShizuku by remember { mutableStateOf(state.shizuku == ShizukuGate.Status.READY) }
                TextButton(onClick = { showShizuku = !showShizuku }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (showShizuku) "ซ่อนวิธีใช้แอป Shizuku" else "หรือใช้แอป Shizuku แทน (ทางเลือก)", style = MaterialTheme.typography.labelLarge)
                }
                if (showShizuku) {
                    val shizukuOk = state.shizuku == ShizukuGate.Status.READY
                    Check(Icons.Rounded.Terminal, "Shizuku", shizukuOk, when (state.shizuku) {
                        ShizukuGate.Status.READY -> "พร้อมใช้งาน"
                        ShizukuGate.Status.NOT_INSTALLED -> "ยังไม่ได้ติดตั้ง"
                        ShizukuGate.Status.NOT_RUNNING -> "ยังไม่ได้เปิด — ต้องเปิดใหม่ทุกครั้งที่รีสตาร์ทเครื่อง"
                        ShizukuGate.Status.NO_PERMISSION -> "ยังไม่ได้อนุญาตให้ OnTumMai ใช้"
                    })
                    when (state.shizuku) {
                        ShizukuGate.Status.NOT_INSTALLED -> Action("ติดตั้ง Shizuku จาก Play Store (ฟรี)") { ShizukuGate.openInstallPage(context) }
                        ShizukuGate.Status.NOT_RUNNING -> Action("เปิดแอป Shizuku") { ShizukuGate.launchShizukuApp(context) }
                        ShizukuGate.Status.NO_PERMISSION -> Action("อนุญาตให้ใช้ Shizuku") { ShizukuGate.requestPermission { onRefresh() } }
                        ShizukuGate.Status.READY -> Unit
                    }
                    if (state.shizuku != ShizukuGate.Status.READY) ShizukuGuide(onOpenDevOptions = { ShizukuGate.openDeveloperOptions(context) })
                }
            }
            Spacer(Modifier.height(12.dp))

            // ---- phone state permission
            Check(Icons.Rounded.PhoneInTalk, "รู้ว่ารับสายหรือวางสายแล้ว", state.phonePermission,
                if (state.phonePermission) "อนุญาตแล้ว" else "ต้องอนุญาต เพื่อเริ่มฟังตอนรับสาย")
            if (!state.phonePermission) Action("อนุญาต") { phoneLauncher.launch(Manifest.permission.READ_PHONE_STATE) }
            Spacer(Modifier.height(12.dp))

            // ---- background start (battery optimisation exemption)
            Check(Icons.Rounded.BatteryChargingFull, "เริ่มฟังเองได้ทันทีที่มีสาย", state.backgroundAllowed,
                if (state.backgroundAllowed) "อนุญาตแล้ว" else "แนะนำ: ถ้าไม่อนุญาต ต้องแตะแจ้งเตือนเพื่อเริ่มฟังทุกครั้ง")
            if (!state.backgroundAllowed) Action("อนุญาตให้ทำงานเบื้องหลัง") {
                // Sideloaded safety feature (not on Play): the exemption is what lets Android 12+
                // start the call listener when a scam call arrives.
                @android.annotation.SuppressLint("BatteryLife")
                val ask = android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.fromParts("package", context.packageName, null))
                // Some OEMs block the direct prompt: fall back to the battery list, then app info.
                com.scamsense.app.util.Intents.openSettings(
                    context, ask,
                    android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", context.packageName, null)),
                )
                onRefresh()
            }
            Spacer(Modifier.height(12.dp))

            // ---- full-screen warning over the call screen
            Check(Icons.Rounded.Fullscreen, "เตือนเต็มจอทับหน้าโทร", state.overlayAllowed,
                if (state.overlayAllowed) "อนุญาตแล้ว" else "แนะนำ: ให้คำเตือนสีแดงขึ้นทันที ไม่ใช่แค่แจ้งเตือน")
            if (!state.overlayAllowed) {
                val scope = rememberCoroutineScope()
                Action("อนุญาตให้แสดงทับแอปอื่น") {
                    scope.launch {
                        // Paired: grant it ourselves over ADB (no hunting through settings).
                        val done = state.builtInPaired && kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.scamsense.app.livecall.adb.BuiltInShell.grantOverlay(context)
                        }
                        if (!done) com.scamsense.app.util.Intents.openSettings(
                            context,
                            android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.fromParts("package", context.packageName, null)),
                            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null)),
                        )
                        onRefresh()
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // ---- speech model
            val model = WhisperModel.byId(settings.liveModel)
            Check(Icons.Rounded.Hearing, "โมเดลแปลงเสียงภาษาไทย", state.modelInstalled && state.nativeAvailable, when {
                !state.nativeAvailable -> "เครื่องนี้ไม่รองรับ"
                state.modelInstalled -> "ติดตั้งแล้ว (${WhisperModels.sizeBytes(context, model) / 1_000_000} MB)"
                else -> "ยังไม่ได้ดาวน์โหลด"
            })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WhisperModel.entries.filter { com.scamsense.app.livecall.SpeechEngines.isAvailable(it) || it == model }.forEach { m ->
                    com.scamsense.app.ui.components.ChoicePill(
                        m.short,
                        selected = m == model,
                        onClick = { onUpdate { it.copy(liveModel = m.id) } },
                        modifier = Modifier.weight(1f),
                        horizontalPadding = 6.dp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(model.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Which size suits this phone (by RAM); a heavier pick gets a plain warning.
            val ram = remember { WhisperModel.ramGb(context) }
            val best = remember { WhisperModel.recommended(context) }
            if (model.engine == WhisperModel.Engine.WHISPER && best.engine == WhisperModel.Engine.ZIPFORMER) {
                // Whisper decodes in 30-second windows: on a phone it can run far behind the
                // caller, so a warning may come a minute late. Say so plainly and offer the switch.
                Spacer(Modifier.height(6.dp))
                Text(
                    "รุ่น \"${model.short}\" แปลงเสียงช้า อาจเตือนช้าไปเป็นนาที แนะนำ \"${best.short}\" ซึ่งเตือนได้ตั้งแต่ปลายสายยังพูดไม่จบประโยค",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(6.dp))
                BigOutlinedButton(
                    "เปลี่ยนเป็นรุ่น \"${best.short}\"",
                    icon = Icons.Rounded.Hearing,
                    onClick = { onUpdate { it.copy(liveModel = best.id) } },
                )
            } else if (ram > 0) Text(
                if (model.minRamGb > ram) "เครื่องนี้ RAM ~$ram GB รุ่นนี้อาจช้าเกินไประหว่างคุย แนะนำ \"${best.short}\""
                else "แนะนำสำหรับเครื่องนี้ (RAM ~$ram GB): \"${best.short}\"",
                style = MaterialTheme.typography.bodySmall,
                color = if (model.minRamGb > ram) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            InstalledModels(selected = model, busy = downloadProgress != null, onChanged = onRefresh)
            if (!state.modelInstalled && state.nativeAvailable) {
                Spacer(Modifier.height(8.dp))
                if (downloadProgress != null) {
                    LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)))
                    Text(
                        when {
                            model.engine == WhisperModel.Engine.ZIPFORMER -> "กำลังดาวน์โหลด ${(downloadProgress * 100).toInt()}%"
                            downloadProgress < 0.75f -> "กำลังดาวน์โหลด ${(downloadProgress * 100).toInt()}%"
                            downloadProgress < 0.94f -> "กำลังแปลงโมเดล ${(downloadProgress * 100).toInt()}%"
                            else -> "กำลังย่อโมเดลให้เร็วขึ้น อาจใช้เวลาหลายนาที อย่าปิดแอป…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    BigOutlinedButton(
                        if (model.engine == WhisperModel.Engine.ZIPFORMER) "ดาวน์โหลดรุ่น \"${model.short}\" (~135 MB, ใช้ Wi-Fi)"
                        else "ดาวน์โหลดและแปลงรุ่น \"${model.short}\" (ใช้ Wi-Fi)",
                        icon = Icons.Rounded.Download, onClick = { onDownloadModel(model) },
                    )
                }
            }
            // Optional, for people who converted the model on a PC: kept small and last so the
            // one-tap download above is the obvious path.
            if (state.nativeAvailable && downloadProgress == null && model.engine == WhisperModel.Engine.WHISPER) {
                ImportModel(model, installed = state.modelInstalled, onDone = onRefresh)
            }
            if (state.shellReady && state.modelInstalled && state.nativeAvailable) {
                Spacer(Modifier.height(12.dp))
                SelfTest(model, onUseFast = { onUpdate { it.copy(liveModel = WhisperModels.fastest().id) } })
            }
            Spacer(Modifier.height(14.dp))

            // ---- switches
            Toggle(
                "เปิดฟังระหว่างคุย",
                if (state.ready) "พร้อมใช้กับสายถัดไป" else "ทำข้อด้านบนให้ครบก่อน",
                settings.liveGuardEnabled && state.ready, enabled = state.ready,
            ) { v -> onUpdate { it.copy(liveGuardEnabled = v) } }
            Toggle("วางสายอัตโนมัติ", "เมื่อแน่ใจว่าเป็นมิจฉาชีพ (แตะยกเลิกได้)",
                settings.liveAutoHangUp, enabled = true) { v -> onUpdate { it.copy(liveAutoHangUp = v) } }
        }
    }
}

private val GUIDE_STEPS = listOf(
    "ติดตั้งแอป Shizuku จาก Play Store (ปุ่มด้านบน)",
    "เปิดโหมดนักพัฒนา: ตั้งค่า → เกี่ยวกับโทรศัพท์ → แตะ \"หมายเลขบิลด์\" 7 ครั้ง",
    "เชื่อมต่อ Wi‑Fi (ไม่ต้องมีอินเทอร์เน็ตก็ได้)",
    "เปิดแอป Shizuku → \"เริ่มผ่าน Wireless debugging\" → \"จับคู่\" ระบบจะขึ้นการแจ้งเตือนรอรหัส",
    "ไปที่ ตัวเลือกสำหรับนักพัฒนา → การแก้ไขข้อบกพร่องแบบไร้สาย → เปิด แล้วแตะ \"จับคู่อุปกรณ์ด้วยรหัสจับคู่\"",
    "พิมพ์รหัส 6 หลักลงในการแจ้งเตือนของ Shizuku",
    "กลับไปแอป Shizuku กด \"เริ่ม\" แล้วกลับมาที่ OnTumMai กด \"อนุญาตให้ใช้ Shizuku\"",
)

/** Shizuku setup as a one-step-per-screen wizard (for the family member helping). */
@Composable
private fun ShizukuGuide(onOpenDevOptions: () -> Unit) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("ดูวิธีเปิด Shizuku ทีละขั้น", style = MaterialTheme.typography.labelLarge)
    }
    if (!open) return
    val steps = GUIDE_STEPS.mapIndexed { i, text ->
        val dev = "นักพัฒนา" in text || "Wireless debugging" in text || "ไร้สาย" in text
        com.scamsense.app.ui.components.WizardStep(
            icon = if (i == 0) Icons.Rounded.Download else Icons.Rounded.Terminal,
            title = "ขั้นที่ ${i + 1}",
            body = text,
            actionLabel = when {
                i == 0 -> "เปิด Play Store"
                dev -> "เปิดตัวเลือกสำหรับนักพัฒนา"
                else -> null
            },
            onAction = when {
                i == 0 -> ({ ShizukuGate.openInstallPage(context); Unit })
                dev -> onOpenDevOptions
                else -> null
            },
        )
    }
    com.scamsense.app.ui.components.StepWizard("ตั้งค่า Shizuku", steps, onClose = { open = false })
}

/**
 * The long-lived shell helper: once it runs, every call is listened to straight away,
 * with no reconnecting, until the phone restarts (then it restarts by itself on Wi‑Fi).
 */
@Composable
private fun HelperStatus(running: Boolean, autoEnable: Boolean, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shell = com.scamsense.app.livecall.adb.BuiltInShell
    var starting by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }
    var blocker by remember { mutableStateOf(shell.lastBlocker) }
    fun start() {
        if (starting) return
        starting = true
        scope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.scamsense.app.livecall.HelperStarter.ensure(context)
            }
            starting = false; tried = true; blocker = shell.lastBlocker
            onRefresh()
        }
    }
    // Back from Settings (e.g. after switching Wireless debugging on): try again by itself.
    LifecycleResumeEffect(running) { if (!running) start(); onPauseOrDispose { } }

    val off = !running && tried && blocker == com.scamsense.app.livecall.adb.BuiltInShell.Blocker.WIRELESS_DEBUGGING_OFF
    Check(Icons.Rounded.Hearing, "ตัวช่วยฟังสาย", running, when {
        running -> "ทำงานอยู่ ไม่ต้องเชื่อมใหม่จนกว่าจะปิดเปิดเครื่อง"
        starting -> "กำลังเริ่ม…"
        off -> "\"การแก้ไขข้อบกพร่องแบบไร้สาย\" ปิดอยู่ เปิดครั้งเดียวแล้วกลับมาที่นี่"
        tried && blocker == com.scamsense.app.livecall.adb.BuiltInShell.Blocker.NO_WIFI -> "ต้องต่อ Wi‑Fi เพื่อเริ่มตัวช่วย"
        tried -> "ยังไม่ทำงาน ตอนนี้ใช้การเชื่อมต่อโดยตรงแทน (ต้องเปิดการแก้ไขข้อบกพร่องแบบไร้สายไว้)"
        else -> "ยังไม่ทำงาน"
    })
    if (!running) {
        Spacer(Modifier.height(8.dp))
        if (off) {
            StepButton("เปิดการแก้ไขข้อบกพร่องแบบไร้สาย", onClick = { ShizukuGate.openDeveloperOptions(context) })
        } else {
            StepButton(if (starting) "กำลังเริ่ม…" else "เริ่มตัวช่วยฟังตอนนี้", enabled = !starting, onClick = { start() })
        }
    }
    if (!autoEnable) {
        // ColorOS / realme block the grant that lets OnTumMai switch Wireless debugging on
        // by itself after a reboot, unless "Disable permission monitoring" is on.
        Spacer(Modifier.height(8.dp))
        Text(
            "หลังปิดเปิดเครื่อง OnTumMai ยังเปิด \"การแก้ไขข้อบกพร่องแบบไร้สาย\" เองไม่ได้ " +
                "ถ้าเป็น OPPO / realme ให้เปิด \"ปิดใช้งานการตรวจสอบสิทธิ์\" (Disable permission monitoring) " +
                "ในตัวเลือกสำหรับนักพัฒนา แล้วกลับมาที่หน้านี้ ครั้งต่อไปแอปจะเปิดให้เอง",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (running) TextButton(onClick = {
            scope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { shell.ensureSecureSettingsGrant(context) }
                onRefresh()
            }
        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("เปิดแล้ว ลองอีกครั้ง", style = MaterialTheme.typography.labelLarge) }
    }
}

/**
 * Every downloaded model with its size and a delete button (asks first). Deleting the model
 * in use turns live listening off until a model is downloaded again or another is chosen.
 */
@Composable
private fun InstalledModels(selected: WhisperModel, busy: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val installed = remember(tick, selected) { WhisperModel.entries.filter { WhisperModels.isInstalled(context, it) } }
    var confirm by remember { mutableStateOf<WhisperModel?>(null) }
    if (installed.isEmpty()) return
    Spacer(Modifier.height(8.dp))
    Text("รุ่นที่ติดตั้งในเครื่อง", style = MaterialTheme.typography.labelLarge)
    for (m in installed) {
        val mb = WhisperModels.sizeBytes(context, m) / 1_000_000
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "\"${m.short}\" · $mb MB" + if (m == selected) " · ใช้อยู่" else "",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { confirm = m }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("ลบรุ่นนี้", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    confirm?.let { m ->
        val inUse = m == selected
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("ลบรุ่น \"${m.short}\"?") },
            text = {
                Text(
                    "คืนพื้นที่ประมาณ ${WhisperModels.sizeBytes(context, m) / 1_000_000} MB" +
                        if (inUse) " · รุ่นนี้ใช้อยู่ ฟังระหว่างคุยจะหยุดทำงานจนกว่าจะเลือกรุ่นอื่นที่ติดตั้งไว้หรือโหลดใหม่" else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    WhisperModels.delete(context, m)
                    android.widget.Toast.makeText(context, "ลบรุ่น \"${m.short}\" แล้ว", android.widget.Toast.LENGTH_SHORT).show()
                    confirm = null; tick++; onChanged()
                }) { Text("ลบ", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("ยกเลิก") } },
        )
    }
}

@Composable
private fun Check(icon: ImageVector, title: String, ok: Boolean, subtitle: String) {
    // Neutral row; only the trailing mark carries state (green check / empty ring).
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (ok) Icon(Icons.Rounded.CheckCircle, contentDescription = "พร้อม", tint = riskColors(RiskLevel.SAFE).main, modifier = Modifier.size(24.dp))
        else Box(Modifier.size(22.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
    }
}

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    StepButton(label, onClick = onClick)
}

/**
 * Button for a step inside the setup checklist: full width and easy to hit (52 dp), but
 * lighter than the screen's main BigButton so a list of steps does not turn into a wall
 * of huge buttons.
 */
@Composable
private fun StepButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(26.dp),
    ) { Text(label, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * Lets the family check the whole chain without making a call: speak into the phone,
 * see the words it understood, how long that took, and the scam score.
 */
@Composable
private fun SelfTest(model: WhisperModel, onUseFast: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("") }
    var outcome by remember(model) { mutableStateOf<LiveSelfTest.Outcome?>(null) }
    BigOutlinedButton(
        if (running) phase.ifBlank { "กำลังเตรียม…" } else "ทดสอบการฟัง: กดแล้วพูดใส่มือถือ 6 วินาที",
        icon = Icons.Rounded.Hearing,
        onClick = {
            if (running || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@BigOutlinedButton
            running = true
            outcome = null
            scope.launch {
                outcome = runCatching { LiveSelfTest.run(context.applicationContext, model) { p -> scope.launch { phase = p } } }
                    .getOrElse { LiveSelfTest.Outcome.Failed("ทดสอบไม่สำเร็จ: ${it.javaClass.simpleName}") }
                running = false
                phase = ""
            }
        },
    )
    Text("ลองพูด เช่น \"ขอรหัส OTP ด่วน แล้วโอนเงินเข้าบัญชีปลอดภัย\"",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    when (val o = outcome) {
        null -> Unit
        is LiveSelfTest.Outcome.Failed -> Text(o.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        is LiveSelfTest.Outcome.Heard -> {
            val slow = o.seconds > o.audioSeconds * 1.5f
            Spacer(Modifier.height(6.dp))
            Text("ได้ยินว่า: \u201c${o.text.ifBlank { "(ไม่เป็นคำพูด)" }}\u201d", style = MaterialTheme.typography.bodyMedium)
            Text("แปลงเสียงใช้เวลา ${"%.1f".format(o.seconds)} วินาที" + if (slow) " — ช้าเกินไปสำหรับระหว่างคุย" else " — เร็วพอ",
                style = MaterialTheme.typography.bodySmall,
                color = if (slow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            o.result?.let { r ->
                Text("ผลตรวจ: ${r.score}/100 ${when (r.level) { RiskLevel.DANGEROUS -> "อันตราย"; RiskLevel.SUSPICIOUS -> "น่าสงสัย"; else -> "ปลอดภัย" }}",
                    style = MaterialTheme.typography.titleSmall)
            }
            if (slow && model != WhisperModels.fastest()) Action("เปลี่ยนเป็นรุ่น \"${WhisperModels.fastest().short}\"", onUseFast)
        }
    }
}

/**
 * Thonburian Whisper (Thai-trained) has no public whisper.cpp build in a phone-sized
 * variant, so the family converts it on a PC (tools/convert_thonburian.py) and imports the
 * .bin here; the app shrinks it to q5_1 on the phone.
 */
@Composable
private fun ImportModel(model: WhisperModel, installed: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        error = null
        phase = "กำลังเตรียม…"
        scope.launch {
            val r = WhisperModels.importModel(context.applicationContext, model, uri) { p -> scope.launch { phase = p } }
            phase = null
            r.onFailure { error = "นำเข้าไม่สำเร็จ: ไฟล์ต้องเป็นโมเดล whisper.cpp (.bin) ที่แปลงด้วยสคริปต์ของ OnTumMai" }
            onDone()
        }
    }
    if (phase != null) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)))
        Text(phase.orEmpty(), style = MaterialTheme.typography.bodySmall)
        return
    }
    TextButton(
        onClick = { picker.launch(arrayOf("application/octet-stream", "*/*")) },
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(
            if (installed) "สำหรับผู้พัฒนา: นำเข้าไฟล์ .bin แทนของเดิม" else "สำหรับผู้พัฒนา: มีไฟล์ .bin ที่แปลงไว้แล้ว? นำเข้าเอง (ไม่จำเป็น)",
            style = MaterialTheme.typography.bodySmall,
        )
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}


/**
 * Built-in pairing: OnTumMai connects to the phone's own Wireless debugging, so no Shizuku
 * app is needed. Pairing happens once; afterwards OnTumMai reconnects (and switches Wireless
 * debugging on) by itself.
 */
@Composable
private fun BuiltInPairing(state: LiveGuardState, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val pairing by com.scamsense.app.livecall.adb.PairingService.state.collectAsStateWithLifecycle()
    var showLog by remember { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        com.scamsense.app.livecall.adb.PairingService.requestCode(context)
        ShizukuGate.openDeveloperOptions(context)
    }
    LaunchedEffect(pairing) { if (pairing is com.scamsense.app.livecall.adb.PairingService.State.Done) onRefresh() }

    if (state.builtInPaired) {
        Check(Icons.Rounded.Link, "จับคู่ในแอปแล้ว", true, "ทำครั้งเดียว ไม่ต้องจับคู่ใหม่")
        Spacer(Modifier.height(8.dp))
        HelperStatus(state.helperRunning, state.autoEnable, onRefresh)
        if (state.helperRunning) {
            TextButton(onClick = { showLog = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("ดูบันทึกการเชื่อมต่อ", style = MaterialTheme.typography.labelLarge)
            }
        } else {
        Spacer(Modifier.height(16.dp))
        // Fallback when automatic discovery is slow on a phone: the Wireless debugging page
        // shows "IP address & Port"; the number after ':' is the connect port.
        var portText by remember { mutableStateOf(com.scamsense.app.livecall.adb.BuiltInShell.savedConnectPort(context)?.toString().orEmpty()) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.OutlinedTextField(
                value = portText,
                onValueChange = { v -> portText = v.filter { it.isDigit() }.take(5) },
                label = { Text("พอร์ตเชื่อมต่อ (ไม่บังคับ)") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                onClick = {
                    portText.toIntOrNull()?.takeIf { it in 1024..65535 }?.let {
                        com.scamsense.app.livecall.adb.BuiltInShell.setConnectPort(context, it)
                        android.widget.Toast.makeText(context, "บันทึกพอร์ตแล้ว", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("บันทึก", style = MaterialTheme.typography.labelLarge) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { showLog = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("ดูบันทึกการเชื่อมต่อ", style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = { com.scamsense.app.livecall.adb.BuiltInShell.forget(context); onRefresh() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("ยกเลิกการจับคู่", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            }
        }
        }
    } else {
        val lost = remember(state) { com.scamsense.app.livecall.adb.BuiltInShell.pairingLost(context) }
        Check(Icons.Rounded.Link, if (lost) "ต้องจับคู่ใหม่" else "จับคู่ในแอป", false,
            if (lost) "โทรศัพท์ยกเลิกการจับคู่ไปแล้ว (เช่น ล้างรายการอุปกรณ์ที่จับคู่) ตั้งค่าทีละขั้นอีกครั้ง"
            else "ทำครั้งเดียว ไม่ต้องลงแอปอื่น")
        Spacer(Modifier.height(8.dp))
        var wizard by remember { mutableStateOf(false) }
        Action("ตั้งค่าทีละขั้น (5 ขั้น)") { wizard = true }
        if (wizard) PairingWizard(onClose = { wizard = false; onRefresh() }, requestCode = {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                com.scamsense.app.livecall.adb.PairingService.requestCode(context)
                ShizukuGate.openDeveloperOptions(context)
            }
        })
        if (pairing is com.scamsense.app.livecall.adb.PairingService.State.Failed) {
            TextButton(onClick = { showLog = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("ดูบันทึกการเชื่อมต่อ (ส่งให้ผู้พัฒนา)", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showLog) {
        val log = remember { "OnTumMai ${com.scamsense.app.BuildConfig.VERSION_NAME}\n" + com.scamsense.app.livecall.adb.AdbLog.text().ifBlank { "(ยังไม่มีบันทึก)" } }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text("บันทึกการเชื่อมต่อ") },
            text = {
                androidx.compose.foundation.layout.Box(Modifier.heightIn(max = 360.dp)) {
                    Text(log, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(android.content.Intent.EXTRA_TEXT, "OnTumMai ${com.scamsense.app.BuildConfig.VERSION_NAME} connection log\n$log")
                    runCatching { context.startActivity(android.content.Intent.createChooser(send, "ส่งบันทึก")) }
                }) { Text("ส่งต่อ") }
            },
            dismissButton = { TextButton(onClick = { showLog = false }) { Text("ปิด") } },
        )
    }
}

/**
 * Built-in pairing as five single screens. Wi‑Fi is checked live, and the wizard jumps to the
 * last step by itself once pairing succeeds.
 */
@Composable
private fun PairingWizard(onClose: () -> Unit, requestCode: () -> Unit) {
    val context = LocalContext.current
    val pairing by com.scamsense.app.livecall.adb.PairingService.state.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val wifi = remember(tick) { com.scamsense.app.livecall.adb.BuiltInShell.onWifi(context) }
    val done = pairing is com.scamsense.app.livecall.adb.PairingService.State.Done
    LaunchedEffect(done) { if (done) step = 4 }
    fun open(action: String) = com.scamsense.app.util.Intents.openSettings(context, action)
    val steps = listOf(
        com.scamsense.app.ui.components.WizardStep(
            Icons.Rounded.Info, "เปิดโหมดนักพัฒนา",
            "ในหน้าเกี่ยวกับโทรศัพท์ แตะ \"หมายเลขบิลด์\" ติดกัน 7 ครั้ง จนขึ้นว่าเป็นนักพัฒนาแล้ว (บางรุ่นอยู่ใน \"เวอร์ชัน\")",
            actionLabel = "เปิดหน้าเกี่ยวกับโทรศัพท์",
            onAction = { open(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS) },
        ),
        com.scamsense.app.ui.components.WizardStep(
            Icons.Rounded.Wifi, "ต่อ Wi‑Fi",
            "ต่อ Wi‑Fi ที่บ้าน หรือฮอตสปอตก็ได้ ไม่ต้องมีอินเทอร์เน็ต",
            actionLabel = "เปิดการตั้งค่า Wi‑Fi",
            onAction = { open(android.provider.Settings.ACTION_WIFI_SETTINGS) },
            extra = { WizardStatus(wifi, if (wifi) "ต่อ Wi‑Fi แล้ว" else "ยังไม่ได้ต่อ Wi‑Fi") },
            canProceed = wifi, waitingLabel = "รอต่อ Wi‑Fi",
        ),
        com.scamsense.app.ui.components.WizardStep(
            Icons.Rounded.Terminal, "เปิด \"การแก้ไขข้อบกพร่องแบบไร้สาย\"",
            "ในตัวเลือกสำหรับนักพัฒนา เปิดสวิตช์ \"การแก้ไขข้อบกพร่องแบบไร้สาย\" แล้วกด \"อนุญาต\"",
            actionLabel = "เปิดตัวเลือกสำหรับนักพัฒนา",
            onAction = { ShizukuGate.openDeveloperOptions(context) },
        ),
        com.scamsense.app.ui.components.WizardStep(
            Icons.Rounded.Link, "ใส่รหัสจับคู่",
            "กดปุ่มด้านล่าง แล้วแตะ \"การแก้ไขข้อบกพร่องแบบไร้สาย\" → \"จับคู่อุปกรณ์ด้วยรหัสจับคู่\" " +
                "จากนั้นลากแถบแจ้งเตือนลง พิมพ์รหัส 6 หลัก เว้นวรรค แล้วตามด้วยเลขหลัง : (เช่น 123456 41235)",
            actionLabel = "เริ่ม และเปิดหน้าจับคู่",
            onAction = requestCode,
            extra = {
                when (val p = pairing) {
                    is com.scamsense.app.livecall.adb.PairingService.State.Waiting ->
                        WizardStatus(false, "รอรหัสในการแจ้งเตือนของ OnTumMai…")
                    is com.scamsense.app.livecall.adb.PairingService.State.Working -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                        Text("กำลังจับคู่…", style = MaterialTheme.typography.bodyMedium)
                    }
                    is com.scamsense.app.livecall.adb.PairingService.State.Failed ->
                        Text(p.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    else -> Unit
                }
            },
            canProceed = done, waitingLabel = "รอจับคู่",
        ),
        com.scamsense.app.ui.components.WizardStep(
            Icons.Rounded.CheckCircle, "จับคู่สำเร็จ",
            "OnTumMai ฟังระหว่างคุยได้แล้ว ต่อไปกด \"ทดสอบการฟัง\" เพื่อลองดู",
        ),
    )
    com.scamsense.app.ui.components.StepWizard("จับคู่ในแอป", steps, onClose = onClose, step = step, onStep = { step = it })
}

@Composable
private fun WizardStatus(ok: Boolean, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(
            if (ok) riskColors(RiskLevel.SAFE).container else MaterialTheme.colorScheme.surfaceVariant,
        ).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ok) Icon(Icons.Rounded.CheckCircle, null, tint = riskColors(RiskLevel.SAFE).main, modifier = Modifier.size(18.dp))
        else androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

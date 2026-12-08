package com.scamsense.app.ui.alert

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.SmsFailed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.edit
import com.scamsense.app.MainActivity
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.data.SenderBlock
import com.scamsense.app.data.withBlockedSender
import com.scamsense.app.guard.LinkGuard
import com.scamsense.app.guard.LinkGuardPolicy
import com.scamsense.app.guard.MessageWatchService
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.app.util.Intents
import kotlinx.coroutines.launch

/**
 * Full screen, on top of whatever is open:
 *  - [Mode.MESSAGE]: a scam message just arrived ("don't tap its link, don't call back").
 *  - [Mode.BROWSER]: a browser came to the front soon after a scam message with a link
 *    ("if you just tapped that link, type nothing into the page").
 * A scam message also offers to block its sender (its notifications are hidden from then on;
 * Android lets only the default SMS app delete the message or use the phone's block list) and,
 * when link checking is off, to turn it on there and then.
 */
class MessageWarningActivity : ComponentActivity() {

    enum class Mode { MESSAGE, BROWSER }

    private var linkGuardOn by mutableStateOf(true)
    private val askLinkGuard = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        LinkGuard.disableIfNotDefault(this)
        linkGuardOn = LinkGuard.isActive(this)
    }

    override fun onResume() {
        super.onResume()
        linkGuardOn = LinkGuard.isActive(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val mode = Mode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: Mode.MESSAGE
        val who = intent.getStringExtra(EXTRA_WHO).orEmpty()
        val scamType = intent.getStringExtra(EXTRA_TYPE)
        val at = intent.getLongExtra(EXTRA_AT, System.currentTimeMillis())
        val hidden = intent.getBooleanExtra(EXTRA_HIDDEN, false)
        val inHistory = intent.getBooleanExtra(EXTRA_IN_HISTORY, false)
        val app = intent.getStringExtra(EXTRA_APP).orEmpty()
        val from = intent.getStringExtra(EXTRA_FROM).orEmpty()
        val canBlock = mode == Mode.MESSAGE && SenderBlock.key(app, from) != null
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = safe(mode)
        })
        val repo = (application as ScamSenseApplication).container.settingsRepository
        val settingsFlow = repo.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle()
            ScamSenseTheme(darkTheme = true, textScale = settings.textScale.factor) {
                MessageWarningContent(
                    mode = mode, who = who, scamType = scamType,
                    minutesAgo = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0), notificationHidden = hidden,
                    caregiverName = settings.caregiverName, caregiverPhone = settings.caregiverPhone,
                    onSafe = { safe(mode) },
                    onCallCaregiver = { Intents.dial(this, settings.caregiverPhone) },
                    onHotline = { Intents.dial(this, Intents.AOC_HOTLINE) },
                    onReasons = if (inHistory) ({
                        startActivity(Intent(this, MainActivity::class.java).setAction(MessageWatchService.ACTION_OPEN_RESULT)
                            .putExtra(MessageWatchService.EXTRA_AT, at).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                        finish()
                    }) else null,
                    onDidNotTap = {
                        snoozeBrowser(this, System.currentTimeMillis() + LinkGuardPolicy.BROWSER_SNOOZE_MS)
                        finish()
                    },
                    sender = if (canBlock) from else null,
                    senderBlocked = canBlock && SenderBlock.find(settings.blockedSenders, app, from) != null,
                    onBlockSender = { lifecycleScope.launch { repo.update { it.withBlockedSender(app, from) } } },
                    onSystemBlock = { systemBlock(from) },
                    linkGuardOff = mode == Mode.MESSAGE && !linkGuardOn,
                    onLinkGuard = {
                        val i = LinkGuard.prepare(this)
                        if (runCatching { askLinkGuard.launch(i) }.isFailure) Intents.openSettings(this, LinkGuard.defaultAppsSettings())
                    },
                )
            }
        }
    }

    /**
     * The phone's own block list (it also stops SMS in the messaging app), with the number on
     * the clipboard to paste: only the default phone or SMS app may add it there directly.
     */
    private fun systemBlock(number: String) {
        runCatching {
            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("เบอร์", number.trim()))
        }
        val opened = runCatching {
            startActivity(Intent(ACTION_MANAGE_BLOCKED_NUMBERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        }.getOrDefault(false)
        Toast.makeText(this,
            if (opened) "คัดลอกเบอร์แล้ว กด \"เพิ่มเบอร์\" แล้ววางเบอร์" else "เปิดหน้าบล็อกของเครื่องไม่ได้ ให้บล็อกในแอปข้อความแทน",
            Toast.LENGTH_LONG).show()
    }

    /** Message: just close. Browser: leave the page, to the home screen. */
    private fun safe(mode: Mode) {
        if (mode == Mode.BROWSER) runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_WHO = "who"
        private const val EXTRA_TYPE = "type"
        private const val EXTRA_AT = "at"
        private const val EXTRA_HIDDEN = "hidden"
        private const val EXTRA_IN_HISTORY = "inHistory"
        /** Messaging app and sender, for "block this sender" (message mode). */
        const val EXTRA_APP = "app"
        const val EXTRA_FROM = "from"
        /** TelecomManager.ACTION_MANAGE_BLOCKED_NUMBERS (API 24). */
        private const val ACTION_MANAGE_BLOCKED_NUMBERS = "android.telecom.action.MANAGE_BLOCKED_NUMBERS"
        private const val PREFS = "browser_warning"

        fun intent(context: Context, mode: Mode, who: String, scamType: String?, at: Long, hidden: Boolean, inHistory: Boolean): Intent =
            Intent(context, MessageWarningActivity::class.java)
                .putExtra(EXTRA_MODE, mode.name).putExtra(EXTRA_WHO, who).putExtra(EXTRA_TYPE, scamType)
                .putExtra(EXTRA_AT, at).putExtra(EXTRA_HIDDEN, hidden).putExtra(EXTRA_IN_HISTORY, inHistory)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        fun snoozeBrowser(context: Context, until: Long) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putLong("snoozedUntil", until) }

        fun browserSnoozedUntil(context: Context): Long =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("snoozedUntil", 0L)
    }
}

@Composable
fun MessageWarningContent(
    mode: MessageWarningActivity.Mode,
    who: String,
    scamType: String?,
    minutesAgo: Long,
    notificationHidden: Boolean,
    caregiverName: String,
    caregiverPhone: String,
    onSafe: () -> Unit,
    onCallCaregiver: () -> Unit,
    onHotline: () -> Unit,
    onReasons: (() -> Unit)?,
    onDidNotTap: () -> Unit,
    /** The sender as the messaging app shows it, when it can be blocked. */
    sender: String? = null,
    senderBlocked: Boolean = false,
    onBlockSender: () -> Unit = {},
    onSystemBlock: () -> Unit = {},
    linkGuardOff: Boolean = false,
    onLinkGuard: () -> Unit = {},
) {
    val from = who.ifBlank { "ผู้ส่งที่ไม่รู้จัก" }
    var confirmBlock by remember { mutableStateOf(false) }
    val kind = scamType?.takeIf { it.isNotBlank() }?.let { "รูปแบบ: $it" }
    if (mode == MessageWarningActivity.Mode.MESSAGE) {
        GuardWarningScreen(
            dangerous = true, icon = Icons.Rounded.SmsFailed,
            title = "ข้อความหลอกลวง!",
            lines = listOfNotNull(
                "ข้อความจาก $from เข้าข่ายมิจฉาชีพ",
                kind,
                if (notificationHidden) "ซ่อนการแจ้งเตือนของข้อความนี้ให้แล้ว" else null,
            ),
            adviceTitle = "อย่าทำตามข้อความนี้",
            advice = listOf(
                "อย่ากดลิงก์ในข้อความ",
                "อย่าโทรกลับเบอร์ที่ให้ไว้ และอย่าแอดไลน์",
                "อย่าโอนเงิน อย่าบอกรหัส OTP หรือรหัสผ่าน",
                "ไม่แน่ใจ โทรถาม{name}ก่อน",
            ),
            safeLabel = "รับทราบ จะไม่ทำตาม",
            onSafe = onSafe,
            caregiverName = caregiverName, caregiverPhone = caregiverPhone,
            onCallCaregiver = onCallCaregiver, onHotline = onHotline,
            secondaryLabel = if (onReasons != null) "ดูว่าทำไมจึงอันตราย" else null,
            onSecondary = { onReasons?.invoke() },
            extra = if (sender == null && !linkGuardOff) null else ({
                if (sender != null && !senderBlocked) {
                    GhostButton(Icons.Rounded.Block, "บล็อกผู้ส่งนี้") { confirmBlock = true }
                } else if (sender != null) {
                    WhiteNote("บล็อก $sender แล้ว ข้อความใหม่จากผู้ส่งนี้จะถูกซ่อนทุกครั้ง")
                    WhiteNote("ข้อความนี้ยังอยู่ในแอปข้อความ ลบเองได้: กดค้างที่ข้อความ แล้วเลือก \"ลบ\" (อย่ากดลิงก์)")
                    if (SenderBlock.isPhone(sender)) GhostButton(Icons.Rounded.PhoneDisabled, "บล็อก SMS ในเครื่องด้วย", onSystemBlock)
                }
                if (linkGuardOff) {
                    GhostButton(Icons.Rounded.Link, "เปิดการตรวจลิงก์", onLinkGuard)
                    WhiteNote("ถ้าเผลอกดลิงก์ในแอปข้อความ OnTumMai จะหยุดไว้ก่อน")
                }
            }),
        )
        if (confirmBlock && sender != null) {
            val phone = SenderBlock.isPhone(sender)
            AlertDialog(
                onDismissRequest = { confirmBlock = false },
                title = { Text("บล็อก $sender?") },
                text = {
                    Text(
                        if (phone) "ข้อความใหม่จากเบอร์นี้จะถูกซ่อนทุกครั้ง และเบอร์นี้จะโทรเข้าและโทรกลับไม่ได้"
                        else "ข้อความใหม่จากชื่อนี้จะถูกซ่อนทุกครั้ง\n\nระวัง: มิจฉาชีพปลอมชื่อธนาคารหรือหน่วยงานได้ " +
                            "ถ้านี่เป็นชื่อที่ส่งข้อความจริงถึงคุณด้วย เช่น ธนาคารของคุณ ข้อความจริงอย่างรหัส OTP จะถูกซ่อนด้วย",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                confirmButton = {
                    TextButton(onClick = { confirmBlock = false; onBlockSender() }) {
                        Text("บล็อก", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("ยกเลิก") } },
            )
        }
    } else {
        val ago = if (minutesAgo < 1) "เมื่อสักครู่" else "เมื่อ $minutesAgo นาทีที่แล้ว"
        GuardWarningScreen(
            dangerous = true, icon = Icons.Rounded.LinkOff,
            title = "ระวัง! อย่ากรอกข้อมูล",
            lines = listOfNotNull("คุณได้รับข้อความหลอกลวงจาก $from $ago", kind, "ถ้าเพิ่งกดลิงก์ในข้อความนั้น หน้าเว็บนี้อาจเป็นของมิจฉาชีพ"),
            adviceTitle = "บนหน้าเว็บนี้",
            advice = listOf(
                "อย่ากรอกรหัสผ่าน รหัส OTP เลขบัตร หรือเลขบัตรประชาชน",
                "อย่าติดตั้งแอปที่หน้าเว็บให้ดาวน์โหลด",
                "ถ้ากรอกไปแล้ว โทรหาธนาคารให้อายัดบัญชีทันที แล้วโทร 1441",
            ),
            safeLabel = "ปิดหน้าเว็บ กลับหน้าหลัก",
            onSafe = onSafe,
            caregiverName = caregiverName, caregiverPhone = caregiverPhone,
            onCallCaregiver = onCallCaregiver, onHotline = onHotline,
            continueLabel = "ไม่ได้กดลิงก์นั้น ใช้งานต่อ",
            holdSeconds = 5,
            onContinue = onDidNotTap,
        )
    }
}

@Composable
private fun WhiteNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f),
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

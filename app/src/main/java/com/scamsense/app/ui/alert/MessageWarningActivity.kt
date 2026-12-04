package com.scamsense.app.ui.alert

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.SmsFailed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.edit
import com.scamsense.app.MainActivity
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.guard.LinkGuardPolicy
import com.scamsense.app.guard.MessageWatchService
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.app.util.Intents

/**
 * Full screen, on top of whatever is open:
 *  - [Mode.MESSAGE]: a scam message just arrived ("don't tap its link, don't call back").
 *  - [Mode.BROWSER]: a browser came to the front soon after a scam message with a link
 *    ("if you just tapped that link, type nothing into the page").
 */
class MessageWarningActivity : ComponentActivity() {

    enum class Mode { MESSAGE, BROWSER }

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
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = safe(mode)
        })
        val settingsFlow = (application as ScamSenseApplication).container.settingsRepository.settings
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
                )
            }
        }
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
) {
    val from = who.ifBlank { "ผู้ส่งที่ไม่รู้จัก" }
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
        )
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

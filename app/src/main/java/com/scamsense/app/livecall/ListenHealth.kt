package com.scamsense.app.livecall

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.data.AppSettings

/**
 * Is in-call listening still able to work? After a reboot, an app update or a lost pairing the
 * protection can stop without the user noticing (older users rarely open the setup screen).
 * The Home screen shows a red row at once; the caregiver gets one SMS if the problem lasts
 * ([GRACE_MS], so a night without Wi‑Fi does not raise an alarm), and one more when it is fixed.
 */
object ListenHealth {

    enum class Problem(val title: String, val detail: String, val sms: String) {
        NOT_SET_UP(
            "การฟังสายหยุดทำงาน",
            "การเชื่อมต่อสำหรับฟังเสียงในสายหายไป แตะเพื่อตั้งค่าใหม่",
            "การเชื่อมต่อสำหรับฟังสายหายไป ต้องตั้งค่าใหม่ในหน้าป้องกันสายโทร",
        ),
        HELPER_DOWN(
            "การฟังสายหยุดทำงาน",
            "ต่อ Wi‑Fi แล้วแตะเพื่อเปิดใหม่",
            "ตัวช่วยฟังสายไม่ทำงาน (มักเกิดหลังเปิดเครื่องใหม่โดยไม่มี Wi‑Fi)",
        ),
        NO_MODEL(
            "การฟังสายหยุดทำงาน",
            "ไม่พบโมเดลแปลงเสียง แตะเพื่อดาวน์โหลดใหม่",
            "ไม่พบโมเดลแปลงเสียงในเครื่อง ต้องดาวน์โหลดใหม่",
        ),
    }

    /** A problem must last this long (and be seen by two checks) before the caregiver is told. */
    const val GRACE_MS = 6L * 60 * 60 * 1000
    private const val PREFS = "listen_health"

    /** Pure: what is wrong, if anything. [helperRunning] = null when the phone needs no helper. */
    fun diagnose(settings: AppSettings, hasRoute: Boolean, helperRunning: Boolean?, modelReady: Boolean): Problem? = when {
        !settings.liveGuardEnabled -> null
        !hasRoute -> Problem.NOT_SET_UP
        !modelReady -> Problem.NO_MODEL
        helperRunning == false -> Problem.HELPER_DOWN
        else -> null
    }

    /** Blocking (tries to restart the helper first). Never call on the main thread. */
    fun check(context: Context, settings: AppSettings): Problem? {
        if (!settings.liveGuardEnabled) return null
        val app = context.applicationContext
        val route = ShellAudio.isAvailable(app)
        val model = WhisperModel.byId(settings.liveModel)
        val modelReady = WhisperModels.isInstalled(app, model) && SpeechEngines.isAvailable(model)
        // Android 11+ keeps a long-lived helper; older phones start one per call.
        val helper = if (route && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HelperClient.isRunning(app) || runCatching { HelperStarter.ensure(app) }.getOrDefault(false)
        } else null
        return diagnose(settings, route, helper, modelReady)
    }

    sealed interface Decision {
        data object None : Decision
        data class Alert(val problem: Problem) : Decision
        data object Recovered : Decision
    }

    /**
     * Pure incident logic. [brokenSince] = 0 when the last check was fine; [checks] = checks
     * that saw the problem; [alerted] = the caregiver was already told about this incident.
     */
    fun decide(problem: Problem?, now: Long, brokenSince: Long, checks: Int, alerted: Boolean): Decision = when {
        problem == null -> if (alerted) Decision.Recovered else Decision.None
        alerted -> Decision.None
        brokenSince > 0 && checks >= 1 && now - brokenSince >= GRACE_MS -> Decision.Alert(problem)
        else -> Decision.None
    }

    fun alertText(problem: Problem): String =
        "OnTumMai: ระบบฟังสายบนมือถือที่คุณดูแลหยุดทำงาน เพราะ${problem.sms} ช่วยเปิดแอป OnTumMai แล้วแตะแถวสีแดงในหน้าแรกด้วย"

    const val RECOVERED_TEXT = "OnTumMai: ระบบฟังสายบนมือถือที่คุณดูแลกลับมาทำงานปกติแล้ว"

    /** Called from the background job (twice a day) and at boot. Blocking. */
    fun runCheck(context: Context, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val settings = kotlinx.coroutines.runBlocking {
            (app as ScamSenseApplication).container.settingsRepository.ensureLoaded()
        }
        val problem = check(app, settings)
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val since = p.getLong("brokenSince", 0L)
        val checks = p.getInt("checks", 0)
        val alerted = p.getBoolean("alerted", false)
        val decision = decide(problem, now, since, checks, alerted)
        com.scamsense.app.livecall.adb.AdbLog.add("listen health: ${problem ?: "ok"} → ${decision.javaClass.simpleName}")
        val canSms = settings.hasCaregiver && CaregiverAlert.hasSmsPermission(app)
        when (decision) {
            is Decision.Alert -> {
                val sent = canSms && CaregiverAlert.sendSmsConfirmed(app, settings.caregiverPhone, alertText(decision.problem)).sent
                // Without a caregiver (or SMS) there is nobody to tell: the red row on Home stays.
                p.edit { putInt("checks", checks + 1); putBoolean("alerted", sent || !canSms) }
            }
            Decision.Recovered -> {
                if (canSms) CaregiverAlert.sendSmsConfirmed(app, settings.caregiverPhone, RECOVERED_TEXT)
                p.edit { clear() }
            }
            Decision.None -> p.edit {
                if (problem == null) clear()
                else { if (since == 0L) putLong("brokenSince", now); putInt("checks", checks + 1) }
            }
        }
    }
}

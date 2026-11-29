package com.scamsense.app.guard

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Stop before you transfer": after a call (or message) that looked like a scam, opening a
 * banking app brings up a full-screen warning, and the caregiver gets one SMS. Scammers
 * usually keep the victim on the line and walk them through the bank app, so this is the
 * last moment to break the spell.
 *
 * Needs Usage access (to see which app is in front). Granted over ADB when built-in
 * listening is paired, else the user switches it on in Settings once.
 */
object TransferGuard {

    /** Something risky just happened: open (or extend) the window and start watching. */
    fun onRisk(context: Context, window: RiskWindow, enabled: Boolean) {
        if (!enabled) return
        val app = context.applicationContext
        RiskWindows.open(app, window)
        if (hasUsageAccess(app)) TransferGuardService.start(app)
    }

    /** App opened, phone rebooted…: resume watching if a window is still open. */
    fun resumeIfNeeded(context: Context, enabled: Boolean) {
        if (!enabled) return
        val app = context.applicationContext
        if (RiskWindows.current(app) != null && hasUsageAccess(app)) TransferGuardService.start(app)
    }

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
        }.getOrDefault(AppOpsManager.MODE_ERRORED)
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Grants Usage access through the paired shell (built-in ADB or the helper). Blocking.
     * False when there is no shell; the caller then opens [usageAccessSettings].
     */
    fun grantUsageAccess(context: Context): Boolean {
        if (hasUsageAccess(context)) return true
        val shell = com.scamsense.app.livecall.adb.BuiltInShell
        if (!shell.isPaired(context) && !com.scamsense.app.livecall.HelperClient.isRunning(context)) return false
        val out = shell.runShell(context, "appops set ${context.packageName} GET_USAGE_STATS allow")
        val ok = hasUsageAccess(context)
        com.scamsense.app.livecall.adb.AdbLog.add("grant usage access: '${out?.trim().orEmpty()}' -> $ok")
        return ok
    }

    fun usageAccessSettings(context: Context): Array<Intent> = arrayOf(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
    )

    /** Caregiver SMS: the older person is opening a bank app right after a scam call. */
    fun caregiverMessage(appLabel: String, w: RiskWindow, atMillis: Long): String {
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(atMillis))
        val who = w.who.ifBlank { "เบอร์ที่ไม่รู้จัก" }
        val kind = w.scamType?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val after = when (w.source) {
            RiskWindow.Source.MESSAGE -> "หลังได้รับข้อความที่เข้าข่ายหลอกลวง$kind"
            else -> "หลังคุยกับเบอร์ $who ที่เข้าข่ายมิจฉาชีพ$kind"
        }
        return "ScamSense แจ้งเตือน: เจ้าของเครื่องกำลังเปิดแอป ${appLabel.ifBlank { "ธนาคาร" }} $after เวลา $time น. " +
            "ระบบเตือนให้หยุดก่อนโอนแล้ว กรุณาโทรหาโดยเร็ว"
    }
}

/** When to show the warning for a banking app coming to the front. Pure, for tests. */
object TransferGuardPolicy {
    /** Same app again within this time (e.g. returning to it from our own screen): no repeat. */
    const val RESHOW_MS = 20_000L
    /** "I checked, continue": quiet for this long. */
    const val SNOOZE_MS = 10 * 60_000L

    fun shouldWarn(
        now: Long,
        window: RiskWindow?,
        snoozedUntil: Long,
        lastWarnAt: Long,
        lastWarnPackage: String?,
        packageName: String,
    ): Boolean {
        if (window == null || !window.isOpen(now)) return false
        if (now < snoozedUntil) return false
        if (packageName == lastWarnPackage && now - lastWarnAt < RESHOW_MS) return false
        return true
    }

    /** Seconds before "continue to transfer" can be pressed: a pause to think. */
    fun holdSeconds(dangerous: Boolean): Int = if (dangerous) 10 else 5
}

package com.scamsense.app.calls

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.scamsense.app.R
import com.scamsense.app.livecall.ScamAlert
import com.scamsense.app.ui.alert.CallBackBlockedActivity
import com.scamsense.core.calls.CallGuard
import com.scamsense.core.engine.PhoneAnalyzer

/**
 * "Don't call the scammer back": an outgoing call to a known scam number (reported, caught on
 * a call or in a message, or +697/+698) is cancelled before it rings and a warning opens.
 * Scammers hang up and wait for the victim to call back, so this closes the second door.
 */
object CallBackGuard {
    private const val PREFS = "call_back_guard"
    /** "I'm sure" lets the same number through for this long. */
    const val ALLOW_MS = 2 * 60_000L
    private const val CHANNEL = "call_back_guard"

    /** Pure: would this number be blocked as a scammer? */
    fun isScamNumber(number: String?, blocked: List<String>): Boolean {
        if (number.isNullOrBlank() || number.none { it.isDigit() }) return false
        return CallGuard.decide(number, CallGuard.Policy(blockedNumbers = blocked)).action == CallGuard.Action.BLOCK
    }

    private fun key(number: String) = PhoneAnalyzer.classify(number).digits

    fun allowOnce(context: Context, number: String, now: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putLong(key(number), now + ALLOW_MS) }
    }

    fun isAllowed(context: Context, number: String, now: Long = System.currentTimeMillis()): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key(number), 0L) > now

    fun roleHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val rm = context.getSystemService(RoleManager::class.java) ?: return false
        return rm.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION) && rm.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION)
    }

    fun roleRequest(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val rm = context.getSystemService(RoleManager::class.java) ?: return null
        return if (rm.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION)) rm.createRequestRoleIntent(RoleManager.ROLE_CALL_REDIRECTION) else null
    }

    /** Opens the warning (over the dialer with "display over other apps", else a heads-up notification). */
    fun showWarning(context: Context, number: String) {
        val intent = CallBackBlockedActivity.intent(context, number)
        val shown = ScamAlert.canShowOnTop(context) && runCatching { context.startActivity(intent); true }.getOrDefault(false)
        if (shown || !CallNotifications.canPost(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "บล็อกการโทรกลับหามิจฉาชีพ", NotificationManager.IMPORTANCE_HIGH))
        }
        val pi = PendingIntent.getActivity(context, 51, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle("ไม่ได้โทรออก: เบอร์นี้คือมิจฉาชีพ")
            .setContentText("OnTumMai หยุดการโทรไป ${PhoneAnalyzer.classify(number).display} แตะเพื่ออ่าน")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setColor(0xFFC81E1E.toInt())
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(5101, n) }
    }
}

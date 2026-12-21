package com.scamsense.app.guard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.scamsense.app.R
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.data.SenderBlock
import com.scamsense.app.data.withSenderHidden
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Checks new SMS and chat messages (LINE, Messenger, Telegram, WhatsApp, Facebook, ...) as they
 * arrive (from their notifications), with [MessageCheck]: on the phone, with the same engine as the
 * manual check, and its links online when that is on. A scam-like
 * message gets a warning notification that opens the full result. A dangerous one (strict
 * mode, the default) also brings up a full-screen warning, and the messaging app's own
 * notification is removed so its link cannot be tapped from there; its links are remembered
 * so [LinkGuard] stops them later. A sender the user blocked ([SenderBlock]) has its
 * notifications removed from then on without being checked. Message text is never sent anywhere (only its
 * links, cut before "?", when online link checking is on); only flagged messages are kept, in the
 * encrypted history (if enabled).
 */
class MessageWatchService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** The latest message check (tests wait for it). */
    @androidx.annotation.VisibleForTesting internal var lastCheck: kotlinx.coroutines.Job? = null

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName || sbn.isOngoing) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
        val app = MessageText.appName(sbn.packageName, defaultSms) ?: return
        val extras = n.extras ?: return
        val text = MessageText.pick(
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            messages(extras),
        )
        val from = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val now = System.currentTimeMillis()
        val first = text != null && dedupe.firstTime(sbn.packageName, text, now)
        // A blocked sender is hidden even for a photo or a repeat; only new messages are checked.
        if (!first && from.isEmpty()) return
        lastCheck = scope.launch {
            if (hideIfBlocked(app, from, sbn.key, count = first, now)) return@launch
            if (first && text != null) check(app, from, text, now, sbn.key)
        }
    }

    /** A sender the user blocked: take the messaging app's notification away. True when hidden. */
    private suspend fun hideIfBlocked(app: String, from: String, key: String, count: Boolean, now: Long): Boolean {
        val repo = (application as ScamSenseApplication).container.settingsRepository
        val sender = SenderBlock.find(repo.ensureLoaded().blockedSenders, app, from) ?: return false
        runCatching { cancelNotification(key) }
        val k = sender.key
        if (count && k != null) repo.update { it.withSenderHidden(k, now) }
        return true
    }

    private suspend fun check(app: String, from: String, text: String, now: Long, key: String? = null) {
        MessageCheck.run(this, app, from, text, now, hideNotification = key?.let { k -> { cancelNotification(k); true } })
    }

    @Suppress("DEPRECATION")
    private fun messages(extras: Bundle): List<CharSequence> =
        extras.getParcelableArray("android.messages") // Notification.EXTRA_MESSAGES (API 24)
           .orEmpty().mapNotNull { (it as? Bundle)?.getCharSequence("text") }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_OPEN_RESULT = "com.scamsense.app.action.OPEN_RESULT"
        const val EXTRA_AT = "at"
        private const val CHANNEL = MessageCheck.CHANNEL
        private val dedupe = MessageText.Dedupe()

        fun isEnabled(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun component(context: Context) = ComponentName(context, MessageWatchService::class.java)

        /** Over the paired shell (no settings hunting, no "restricted setting" block). Blocking. */
        fun grant(context: Context): Boolean {
            if (isEnabled(context)) return true
            val shell = com.scamsense.app.livecall.adb.BuiltInShell
            if (!shell.isPaired(context) && !com.scamsense.app.livecall.HelperClient.isRunning(context)) return false
            val out = shell.runShell(context, "cmd notification allow_listener ${component(context).flattenToString()}")
            Thread.sleep(300)
            val ok = isEnabled(context)
            com.scamsense.app.livecall.adb.AdbLog.add("grant notification access: '${out?.trim().orEmpty()}' -> $ok")
            return ok
        }

        fun settingsIntents(context: Context): Array<Intent> = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString()))
            }
            add(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }.toTypedArray()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "ตรวจข้อความอัตโนมัติ", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "เตือนเมื่อ SMS หรือข้อความแชทเข้าข่ายมิจฉาชีพ"
                })
            }
        }
    }
}

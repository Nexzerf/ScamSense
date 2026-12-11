package com.scamsense.app.guard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.scamsense.app.MainActivity
import com.scamsense.app.R
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.calls.CallNotifications
import com.scamsense.app.data.SenderBlock
import com.scamsense.app.data.withBlocked
import com.scamsense.app.data.withSenderHidden
import com.scamsense.app.ui.alert.MessageWarningActivity
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.UserRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Checks new SMS / LINE / Messenger / WhatsApp messages as they arrive (from their
 * notifications), on the phone, with the same engine as the manual check. A scam-like
 * message gets a warning notification that opens the full result. A dangerous one (strict
 * mode, the default) also brings up a full-screen warning, and the messaging app's own
 * notification is removed so its link cannot be tapped from there; its links are remembered
 * so [LinkGuard] stops them later. A sender the user blocked ([SenderBlock]) has its
 * notifications removed from then on without being checked. Message text is never sent anywhere; only flagged
 * messages are kept, in the encrypted history (if enabled).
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
        val container = (application as ScamSenseApplication).container
        val settings = container.settingsRepository.ensureLoaded()
        if (!settings.messageGuard) return
        val outcome = runCatching {
            container.analyzer.analyze(CheckType.MESSAGE, text, UserRules(settings.customBlockWords, settings.blockedNumbers))
        }.getOrNull() as? AnalysisOutcome.Success ?: return
        val r = outcome.result
        if (r.level == RiskLevel.SAFE) return
        val who = listOf(app, from).filter { it.isNotBlank() }.joinToString(" · ")
        val saved = r.copy(summary = "ข้อความจาก $who: ${r.summary}", analyzedAt = now)
        if (settings.saveHistory) container.historyRepository.add(saved)
        val dangerous = r.level == RiskLevel.DANGEROUS
        FlaggedLinks.add(this, r.extractedUrls, dangerous, who, now)
        val strict = dangerous && settings.strictMessageGuard
        // The messaging app's own notification would let the link be tapped: take it away.
        val hidden = strict && key != null && runCatching { cancelNotification(key); true }.getOrDefault(false)
        if (dangerous) {
            ProtectionStats.record(this, ProtectionStats.Event.DANGEROUS_MESSAGE, now)
            // "Call us back on 08x…": block calling those numbers (official numbers are kept out).
            if (settings.autoBlockScamNumbers && r.extractedPhones.isNotEmpty()) {
                container.settingsRepository.update { it.withBlocked(r.extractedPhones, com.scamsense.app.data.BlockSource.MESSAGE) }
            }
            // A scam link often leads to "log in to your bank": watch the bank apps for a while.
            TransferGuard.onRisk(this, RiskWindow(now, now + RiskWindow.DANGEROUS_MS, who, true, RiskWindow.Source.MESSAGE, r.matchedScamType),
                settings.transferGuard)
        }
        val fullScreen = if (strict) {
            MessageWarningActivity.intent(this, MessageWarningActivity.Mode.MESSAGE, who, r.matchedScamType, now, hidden, settings.saveHistory)
                .putExtra(MessageWarningActivity.EXTRA_APP, app).putExtra(MessageWarningActivity.EXTRA_FROM, from)
        } else null
        val shown = fullScreen != null && com.scamsense.app.livecall.ScamAlert.canShowOnTop(this) &&
            runCatching { startActivity(fullScreen); true }.getOrDefault(false)
        warn(saved, who, text, settings.saveHistory, if (shown) null else fullScreen)
    }

    /** [fullScreen]: shown from the notification when it could not be opened directly. */
    private fun warn(r: RiskResult, who: String, text: String, inHistory: Boolean, fullScreen: Intent? = null) {
        if (!CallNotifications.canPost(this)) return
        ensureChannel(this)
        val dangerous = r.level == RiskLevel.DANGEROUS
        // Open the saved result; without history, check the text again from the share flow.
        val open = if (inHistory) Intent(this, MainActivity::class.java).setAction(ACTION_OPEN_RESULT).putExtra(EXTRA_AT, r.analyzedAt)
        else Intent(this, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(this, r.analyzedAt.toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = if (dangerous) "อันตราย! ข้อความจาก $who" else "ระวัง ข้อความจาก $who น่าสงสัย"
        val body = listOfNotNull(
            r.matchedScamType,
            if (dangerous) "อย่ากดลิงก์ อย่าโทรกลับ และอย่าโอนเงิน" else "ตรวจให้แน่ใจก่อนทำตาม",
            "แตะเพื่อดูเหตุผล",
        ).joinToString("\n")
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle(title)
            .setContentText(body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setColor(if (dangerous) 0xFFC81E1E.toInt() else 0xFFB45309.toInt())
            .setContentIntent(pi)
            .setAutoCancel(true)
            .apply {
                if (fullScreen != null) setFullScreenIntent(PendingIntent.getActivity(this@MessageWatchService, 7000 + (r.analyzedAt % 1000).toInt(),
                    fullScreen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT), true)
            }
            .build()
        runCatching { getSystemService(NotificationManager::class.java)?.notify(6000 + (r.analyzedAt % 1000).toInt(), notification) }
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
        private const val CHANNEL = "message_guard"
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

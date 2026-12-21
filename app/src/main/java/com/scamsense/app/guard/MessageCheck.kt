package com.scamsense.app.guard

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import com.scamsense.app.MainActivity
import com.scamsense.app.R
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.calls.CallNotifications
import com.scamsense.app.data.withBlocked
import com.scamsense.app.ui.alert.MessageWarningActivity
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.RiskSignal
import com.scamsense.core.engine.SignalCategory
import com.scamsense.core.engine.UserRules

/**
 * One message, from a notification ([MessageWatchService]) or from a chat screen
 * ([ChatScreenService]), checked and acted on the same way: on the phone first, then its links
 * with OnTumMai's link checker when "check links online too" is on. A scam-like message gets a
 * warning notification; a dangerous one (strict mode) a full-screen warning too.
 */
object MessageCheck {

    /** Asks the link checker; replaced in tests. */
    @VisibleForTesting
    var online: suspend (url: String, timeoutMs: Int) -> OnlineLinkCheck.Answer? = { u, t -> OnlineLinkCheck.check(u, t) }

    /** At most this many links of one message are asked about. */
    private const val MAX_LINKS = 3
    /** In the background the server may need up to a minute to wake. */
    private const val BACKGROUND_WAIT_MS = 70_000

    /**
     * Checks [text] from [app] ([from]: the sender or chat, if known). [hideNotification]: takes the
     * messaging app's own notification away (notifications only); true when it did.
     * Returns the result when the message was flagged, else null.
     */
    suspend fun run(
        context: Context, app: String, from: String, text: String, now: Long,
        hideNotification: (() -> Boolean)? = null,
    ): RiskResult? {
        val container = (context.applicationContext as ScamSenseApplication).container
        val settings = container.settingsRepository.ensureLoaded()
        if (!settings.messageGuard) return null
        val outcome = runCatching {
            container.analyzer.analyze(CheckType.MESSAGE, text, UserRules(settings.customBlockWords, settings.blockedNumbers))
        }.getOrNull() as? AnalysisOutcome.Success ?: return null
        var r = outcome.result
        if (settings.onlineLinkCheck && r.level != RiskLevel.DANGEROUS && r.extractedUrls.isNotEmpty()) {
            val answers = r.extractedUrls.take(MAX_LINKS).mapNotNull { u -> runCatching { online(u, BACKGROUND_WAIT_MS) }.getOrNull() }
            r = escalate(r, answers)
        }
        if (r.level == RiskLevel.SAFE) return null
        val who = listOf(app, from).filter { it.isNotBlank() }.joinToString(" · ")
        val saved = r.copy(summary = "ข้อความจาก $who: ${r.summary}", analyzedAt = now)
        if (settings.saveHistory) container.historyRepository.add(saved)
        val dangerous = r.level == RiskLevel.DANGEROUS
        FlaggedLinks.add(context, r.extractedUrls, dangerous, who, now)
        val strict = dangerous && settings.strictMessageGuard
        // The messaging app's own notification would let the link be tapped: take it away.
        val hidden = strict && hideNotification != null && runCatching { hideNotification() }.getOrDefault(false)
        if (dangerous) {
            ProtectionStats.record(context, ProtectionStats.Event.DANGEROUS_MESSAGE, now)
            // "Call us back on 08x…": block calling those numbers (official numbers are kept out).
            if (settings.autoBlockScamNumbers && r.extractedPhones.isNotEmpty()) {
                container.settingsRepository.update { it.withBlocked(r.extractedPhones, com.scamsense.app.data.BlockSource.MESSAGE) }
            }
            // A scam link often leads to "log in to your bank": watch the bank apps for a while.
            TransferGuard.onRisk(context, RiskWindow(now, now + RiskWindow.DANGEROUS_MS, who, true, RiskWindow.Source.MESSAGE, r.matchedScamType),
                settings.transferGuard)
        }
        val fullScreen = if (strict) {
            MessageWarningActivity.intent(context, MessageWarningActivity.Mode.MESSAGE, who, r.matchedScamType, now, hidden, settings.saveHistory)
                .putExtra(MessageWarningActivity.EXTRA_APP, app).putExtra(MessageWarningActivity.EXTRA_FROM, from)
        } else null
        val shown = fullScreen != null && com.scamsense.app.livecall.ScamAlert.canShowOnTop(context) &&
            runCatching { context.startActivity(fullScreen); true }.getOrDefault(false)
        warn(context, saved, who, text, settings.saveHistory, if (shown) null else fullScreen)
        return saved
    }

    /**
     * The on-device result with the link checker's answers: a link the server finds dangerous
     * (Safe Browsing, URLhaus, a look-alike) makes the message dangerous; a suspicious one (a domain
     * registered days ago, a gambling name) makes a "safe" message suspicious.
     */
    fun escalate(r: RiskResult, answers: List<OnlineLinkCheck.Answer>): RiskResult {
        val bad = answers.filter { it.dangerous }
        val odd = answers.filter { it.suspicious }
        if (bad.isEmpty() && odd.isEmpty()) return r
        val signals = (bad + odd).flatMap { a -> a.reasons.ifEmpty { listOf(if (a.dangerous) "ลิงก์อยู่ในรายการเว็บอันตราย" else "ลิงก์น่าสงสัย") } }
            .distinct().map { RiskSignal(SignalCategory.LINK, it, "ตรวจลิงก์ออนไลน์กับระบบตรวจลิงก์ของ OnTumMai", if (bad.isNotEmpty()) 60 else 25) }
        return if (bad.isNotEmpty()) {
            r.copy(level = RiskLevel.DANGEROUS, score = maxOf(r.score, 90), shouldBlock = true, signals = signals + r.signals,
                matchedScamType = r.matchedScamType ?: "ลิงก์เว็บอันตราย")
        } else if (r.level == RiskLevel.SAFE) {
            r.copy(level = RiskLevel.SUSPICIOUS, score = maxOf(r.score, 50), signals = signals + r.signals)
        } else r.copy(signals = signals + r.signals)
    }

    const val CHANNEL = "message_guard"

    /** [fullScreen]: shown from the notification when it could not be opened directly. */
    private fun warn(context: Context, r: RiskResult, who: String, text: String, inHistory: Boolean, fullScreen: Intent? = null) {
        if (!CallNotifications.canPost(context)) return
        MessageWatchService.ensureChannel(context)
        val dangerous = r.level == RiskLevel.DANGEROUS
        // Open the saved result; without history, check the text again from the share flow.
        val open = if (inHistory) Intent(context, MainActivity::class.java).setAction(MessageWatchService.ACTION_OPEN_RESULT)
            .putExtra(MessageWatchService.EXTRA_AT, r.analyzedAt)
        else Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, r.analyzedAt.toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = if (dangerous) "อันตราย! ข้อความจาก $who" else "ระวัง ข้อความจาก $who น่าสงสัย"
        val body = listOfNotNull(
            r.matchedScamType,
            if (dangerous) "อย่ากดลิงก์ อย่าโทรกลับ และอย่าโอนเงิน" else "ตรวจให้แน่ใจก่อนทำตาม",
            "แตะเพื่อดูเหตุผล",
        ).joinToString("\n")
        val notification = NotificationCompat.Builder(context, CHANNEL)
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
                if (fullScreen != null) setFullScreenIntent(PendingIntent.getActivity(context, 7000 + (r.analyzedAt % 1000).toInt(),
                    fullScreen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT), true)
            }
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java)?.notify(6000 + (r.analyzedAt % 1000).toInt(), notification) }
    }
}

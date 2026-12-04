package com.scamsense.app.guard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.scamsense.app.R
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.livecall.CaregiverAlert
import com.scamsense.app.livecall.ScamAlert
import com.scamsense.app.ui.alert.MessageWarningActivity
import com.scamsense.app.ui.alert.TransferWarningActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Runs only while a [RiskWindow] is open (at most ~30 minutes after a suspicious call),
 * with a visible notification. Every 1.5 s it asks Usage stats which app came to the front;
 * a banking app brings up [TransferWarningActivity], a browser soon after a dangerous message
 * with a link brings up [MessageWarningActivity]. Nothing is recorded or sent anywhere.
 */
class TransferGuardService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var lastQuery = 0L
    private var lastSeen = 0L
    private var lastWarnAt = 0L
    private var lastWarnPackage: String? = null
    private val labels = HashMap<String, String>()

    /**
     * New apps while the window is open: scammers have the victim install a remote-control
     * or fake app during the call. (PACKAGE_ADDED only reaches receivers registered at runtime.)
     */
    private val installs = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            val pkg = i.data?.schemeSpecificPart ?: return
            val pending = goAsync()
            scope.launch {
                try {
                    val w = RiskWindows.current(c) ?: return@launch
                    val risky = AppScanner.check(c, pkg)
                    if (risky != null) {
                        AppScanNotifier.notifyRisky(c, AppScanner.newlyFound(c, listOf(risky)), "ติดตั้งหลัง${w.source.label}")
                    } else if (!AppRisk.fromStore(AppScanner.installer(packageManager, pkg))) {
                        AppScanNotifier.notifyInstalledDuringRisk(c, label(pkg).ifBlank { pkg }, w)
                    }
                } finally {
                    pending.finish()
                }
            }
        }
    }
    private var installsRegistered = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            RiskWindows.close(this)
            stopNow()
            return START_NOT_STICKY
        }
        val w = RiskWindows.current(this)
        if (w == null) { stopNow(); return START_NOT_STICKY }
        ensureChannels(this)
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, watchingNotification(w),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: RuntimeException) {
            stopSelf(); return START_NOT_STICKY
        }
        if (!installsRegistered) {
            installsRegistered = true
            ContextCompat.registerReceiver(this, installs,
                android.content.IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") },
                ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        if (loop?.isActive != true) loop = scope.launch { watch() }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        val settingsRepo = (application as ScamSenseApplication).container.settingsRepository
        // First look back a few minutes: the bank app may already be open (the scammer
        // often has the victim open it before the scam words are even said).
        lastQuery = System.currentTimeMillis() - LOOK_BACK_MS
        var shownUntil = 0L
        while (scope.isActive) {
            val now = System.currentTimeMillis()
            val w = RiskWindows.current(this, now) ?: break
            if (!settingsRepo.ensureLoaded().transferGuard || !TransferGuard.hasUsageAccess(this)) break
            if (w.until != shownUntil) { shownUntil = w.until; notify(watchingNotification(w)) }
            runCatching { check(now) }
            delay(POLL_MS)
        }
        stopNow()
    }

    private suspend fun check(now: Long) {
        val usm = getSystemService(UsageStatsManager::class.java) ?: return
        val events = usm.queryEvents(lastQuery - 1_000, now) ?: return
        lastQuery = now
        val e = UsageEvents.Event()
        var front: String? = null
        var frontAt = lastSeen
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && e.timeStamp > frontAt) {
                front = e.packageName; frontAt = e.timeStamp
            }
        }
        val pkg = front ?: return
        lastSeen = frontAt
        if (pkg == packageName) return
        if (pkg in browsers) { checkBrowser(now, frontAt); return }
        val label = label(pkg)
        if (!BankApps.isBankApp(pkg, label)) return
        val w = RiskWindows.current(this, now)
        if (!TransferGuardPolicy.shouldWarn(now, w, RiskWindows.snoozedUntil(this), lastWarnAt, lastWarnPackage, pkg)) return
        lastWarnAt = now; lastWarnPackage = pkg
        warn(w!!, label.ifBlank { pkg }, now)
    }

    private val browsers by lazy { runCatching { LinkGuard.browsers(this).toSet() }.getOrDefault(emptySet()) }
    private var lastBrowserWarnAt = 0L

    /**
     * A browser came to the front after a dangerous message with a link: the link may just have
     * been tapped. Not needed when link checking is on (every link was checked on the way in).
     */
    private fun checkBrowser(now: Long, frontAt: Long) {
        val msg = FlaggedLinks.latestDangerous(this, LinkGuardPolicy.BROWSER_WINDOW_MS, now) ?: return
        if (frontAt < msg.at) return
        if (!LinkGuardPolicy.shouldWarnBrowser(now, msg.at, MessageWarningActivity.browserSnoozedUntil(this), lastBrowserWarnAt,
                LinkGuard.isActive(this))) return
        lastBrowserWarnAt = now
        val intent = MessageWarningActivity.intent(this, MessageWarningActivity.Mode.BROWSER, msg.from,
            RiskWindows.current(this, now)?.scamType, msg.at, hidden = false, inHistory = false)
        val shown = ScamAlert.canShowOnTop(this) && runCatching { startActivity(intent); true }.getOrDefault(false)
        if (!shown) {
            val pi = PendingIntent.getActivity(this, 33, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            notify(NotificationCompat.Builder(this, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_logo)
                .setContentTitle("ระวัง! อย่ากรอกข้อมูลบนหน้าเว็บ")
                .setContentText("คุณเพิ่งได้รับข้อความหลอกลวง ถ้ากดลิงก์จากข้อความนั้น อย่ากรอกรหัสหรือ OTP")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setColor(0xFFC81E1E.toInt())
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .setAutoCancel(true)
                .build(), BROWSER_ALERT_ID)
        }
    }

    private suspend fun warn(w: RiskWindow, appLabel: String, now: Long) {
        ProtectionStats.record(this, ProtectionStats.Event.TRANSFER_WARNING, now)
        val intent = TransferWarningActivity.intent(this, appLabel)
        val shown = ScamAlert.canShowOnTop(this) && runCatching { startActivity(intent); true }.getOrDefault(false)
        if (!shown) {
            // No "display over other apps": a heads-up notification that opens the warning.
            val pi = PendingIntent.getActivity(this, 31, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(this, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_logo)
                .setContentTitle(if (w.dangerous) "หยุดก่อนโอนเงิน!" else "ก่อนโอนเงิน ตรวจให้แน่ใจ")
                .setContentText("คุณเพิ่งคุยกับ${w.source.label} แตะเพื่ออ่านก่อนโอน")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setColor(0xFFC81E1E.toInt())
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .setAutoCancel(true)
                .build()
            notify(n, ALERT_ID)
        }
        // One SMS per window, and only when OnTumMai was sure it was a scam.
        if (w.dangerous && !w.smsSent) {
            val s = (application as ScamSenseApplication).container.settingsRepository.ensureLoaded()
            if (s.hasCaregiver && s.alertCaregiverSms && CaregiverAlert.hasSmsPermission(this)) {
                RiskWindows.save(this, w.copy(smsSent = true))
                val res = CaregiverAlert.sendSmsConfirmed(this, s.caregiverPhone, TransferGuard.caregiverMessage(appLabel, w, now))
                com.scamsense.app.livecall.adb.AdbLog.add("transfer guard SMS: ${res.outcome} ${res.detail}")
            }
        }
    }

    private fun label(pkg: String): String = labels.getOrPut(pkg) {
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("")
    }

    private fun watchingNotification(w: RiskWindow): Notification {
        val until = SimpleDateFormat("HH:mm", Locale.US).format(Date(w.until))
        val stop = PendingIntent.getService(this, 32, Intent(this, TransferGuardService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, WATCH_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle("OnTumMai เฝ้าระวังการโอนเงิน ถึง $until น.")
            .setContentText("หลัง${w.source.label} จะเตือนถ้ามีการเปิดแอปธนาคาร")
            .setStyle(NotificationCompat.BigTextStyle().bigText("หลัง${w.source.label} จะเตือนถ้ามีการเปิดแอปธนาคาร"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "หยุดเฝ้าระวัง", stop)
            .build()
    }

    private fun notify(n: Notification, id: Int = NOTIFICATION_ID) {
        runCatching { getSystemService(NotificationManager::class.java)?.notify(id, n) }
    }

    private fun stopNow() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (installsRegistered) runCatching { unregisterReceiver(installs) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.scamsense.app.transfer.START"
        const val ACTION_STOP = "com.scamsense.app.transfer.STOP"
        private const val WATCH_CHANNEL = "transfer_guard"
        private const val ALERT_CHANNEL = "transfer_alert"
        private const val NOTIFICATION_ID = 4201
        private const val ALERT_ID = 4202
        private const val BROWSER_ALERT_ID = 4203
        private const val POLL_MS = 1_500L
        private const val LOOK_BACK_MS = 5 * 60_000L

        fun start(context: Context): Boolean = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, TransferGuardService::class.java).setAction(ACTION_START))
            true
        }.getOrDefault(false) // Android 12+ may refuse from the background; MainActivity retries on open

        fun stop(context: Context) {
            runCatching { context.startService(Intent(context, TransferGuardService::class.java).setAction(ACTION_STOP)) }
                .onFailure { RiskWindows.close(context) }
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(WATCH_CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(WATCH_CHANNEL, "เฝ้าระวังการโอนเงิน", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "แสดงขณะ OnTumMai เฝ้าระวังหลังสายที่น่าสงสัย"
                })
            }
            if (nm.getNotificationChannel(ALERT_CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(ALERT_CHANNEL, "เตือนก่อนโอนเงิน", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "เตือนเมื่อเปิดแอปธนาคารหลังคุยกับเบอร์ที่น่าสงสัย"
                })
            }
        }
    }
}

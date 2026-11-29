package com.scamsense.app.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.scamsense.app.MainActivity
import com.scamsense.app.R
import com.scamsense.app.calls.CallNotifications

/** "A risky app is on this phone" notifications; a tap opens the app check screen. */
object AppScanNotifier {
    const val ACTION_OPEN_APP_SCAN = "com.scamsense.app.action.OPEN_APP_SCAN"
    private const val CHANNEL = "app_scan"

    fun notifyRisky(context: Context, apps: List<RiskyApp>, note: String? = null) {
        if (apps.isEmpty()) return
        val first = apps.first()
        val title = if (apps.size == 1) "ระวัง! แอป \"${first.facts.label}\" ${if (first.dangerous) "อาจเป็นอันตราย" else "ควรตรวจดู"}"
        else "พบแอปที่ควรตรวจ ${apps.size} แอป"
        val body = listOfNotNull(note, first.reasons.firstOrNull(), "แตะเพื่อดูและลบ").joinToString("\n")
        post(context, title, body, first.facts.packageName.hashCode())
    }

    /** An app was installed from a file while a scam-like call/message was recent. */
    fun notifyInstalledDuringRisk(context: Context, label: String, w: RiskWindow) {
        post(context, "เพิ่งมีการติดตั้งแอป \"$label\"",
            "ติดตั้งหลัง${w.source.label} มิจฉาชีพมักหลอกให้ติดตั้งแอปเพื่อควบคุมเครื่อง ถ้าไม่ได้ตั้งใจ ให้ลบทันที\nแตะเพื่อดูและลบ",
            label.hashCode())
    }

    private fun post(context: Context, title: String, body: String, id: Int) {
        if (!CallNotifications.canPost(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "แอปเสี่ยงในเครื่อง", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "เตือนเมื่อพบแอปควบคุมเครื่องหรือแอปปลอม"
            })
        }
        val open = Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_APP_SCAN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, 41, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle(title)
            .setContentText(body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColor(0xFFC81E1E.toInt())
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(5000 + (id and 0xFFF), n) }
    }
}

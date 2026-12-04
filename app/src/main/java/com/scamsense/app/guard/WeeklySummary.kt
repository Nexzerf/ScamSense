package com.scamsense.app.guard

import android.content.Context
import androidx.core.content.edit
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.livecall.CaregiverAlert
import java.util.Calendar
import java.util.TimeZone

/**
 * Once a week the caregiver gets one short SMS: what OnTumMai caught (or that all was
 * quiet, which also tells them the protection is still running). Counts only — never
 * numbers or message text.
 */
object WeeklySummary {

    const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
    private const val PREFS = "weekly_summary"
    private val MONTHS = arrayOf("ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.", "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.")

    /** Order and wording in the SMS. */
    private val LINES = listOf(
        ProtectionStats.Event.SCAM_CALL to "สายมิจฉาชีพ",
        ProtectionStats.Event.HUNG_UP to "วางสายให้",
        ProtectionStats.Event.CALL_BLOCKED to "บล็อกเบอร์อันตราย",
        ProtectionStats.Event.CALL_BACK_BLOCKED to "หยุดการโทรกลับหามิจฉาชีพ",
        ProtectionStats.Event.DANGEROUS_MESSAGE to "ข้อความอันตราย",
        ProtectionStats.Event.TRANSFER_WARNING to "เตือนก่อนโอนเงิน",
        ProtectionStats.Event.RISKY_APP to "แอปเสี่ยง",
        ProtectionStats.Event.MANUAL_DANGER to "ตรวจเองแล้วพบอันตราย",
        ProtectionStats.Event.LINK_BLOCKED to "ขวางลิงก์อันตราย",
    )

    /** The SMS text. Pure. */
    fun text(counts: Map<ProtectionStats.Event, Int>, from: Long, to: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val range = "${day(from, zone)}-${day(to, zone)}"
        val parts = LINES.mapNotNull { (e, label) -> counts[e]?.takeIf { it > 0 }?.let { "$label $it" } }
        return if (parts.isEmpty()) {
            "OnTumMai สรุปสัปดาห์ ($range): ไม่พบสายหรือข้อความอันตราย ระบบป้องกันยังทำงานปกติ"
        } else {
            val worry = counts[ProtectionStats.Event.TRANSFER_WARNING] ?: 0
            "OnTumMai สรุปสัปดาห์ ($range): " + parts.joinToString(", ") +
                if (worry > 0) " มีการเปิดแอปธนาคารหลังสายน่าสงสัย ควรโทรถามว่าไม่ได้โอนเงิน" else " โทรคุยกันสักนิดก็ดี"
        }
    }

    /**
     * Due when a week has passed since the last summary. The first run only starts the
     * clock (a summary after one day would be misleading).
     */
    fun due(now: Long, lastSent: Long): Boolean = lastSent > 0 && now - lastSent >= WEEK_MS - SLACK_MS

    /** The job runs twice a day; allow a little early so the day of the week does not drift. */
    private const val SLACK_MS = 2L * 60 * 60 * 1000

    private fun day(t: Long, zone: TimeZone): String {
        val c = Calendar.getInstance(zone).apply { timeInMillis = t }
        return "${c.get(Calendar.DAY_OF_MONTH)} ${MONTHS[c.get(Calendar.MONTH)]}"
    }

    /** Called from [DailyCheckJob]. Blocking. */
    fun sendIfDue(context: Context, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = p.getLong("lastSent", 0L)
        if (last == 0L) { p.edit { putLong("lastSent", now) }; return }
        if (!due(now, last)) return
        val settings = kotlinx.coroutines.runBlocking {
            (app as ScamSenseApplication).container.settingsRepository.ensureLoaded()
        }
        if (!settings.weeklySummary || !settings.hasCaregiver || !CaregiverAlert.hasSmsPermission(app)) {
            p.edit { putLong("lastSent", now) } // keep the weekly rhythm; nothing to send
            return
        }
        val res = CaregiverAlert.sendSmsConfirmed(app, settings.caregiverPhone, text(ProtectionStats.counts(app, last, now), last, now))
        com.scamsense.app.livecall.adb.AdbLog.add("weekly summary SMS: ${res.outcome} ${res.detail}")
        // On failure try again at the next run (12 h later), not next week.
        if (res.sent) p.edit { putLong("lastSent", now) }
    }
}

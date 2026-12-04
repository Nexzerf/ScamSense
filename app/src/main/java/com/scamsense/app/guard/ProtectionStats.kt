package com.scamsense.app.guard

import android.content.Context
import androidx.core.content.edit

/**
 * Counts what OnTumMai did for the user (scam calls caught, dangerous messages, …) so the
 * app and the weekly caregiver SMS can say "this week OnTumMai stopped N scams".
 * Only counts and times are kept — never numbers or message text.
 */
object ProtectionStats {

    enum class Event(val label: String) {
        CALL_BLOCKED("บล็อกสายเบอร์อันตราย"),
        CALL_BACK_BLOCKED("ห้ามโทรกลับหามิจฉาชีพ"),
        SCAM_CALL("สายที่เข้าข่ายมิจฉาชีพ"),
        HUNG_UP("วางสายมิจฉาชีพให้"),
        DANGEROUS_MESSAGE("ข้อความอันตรายที่ตรวจพบเอง"),
        TRANSFER_WARNING("เตือนก่อนเปิดแอปธนาคาร"),
        RISKY_APP("แอปเสี่ยงในเครื่อง"),
        MANUAL_DANGER("ตรวจแล้วพบอันตราย"),
        LINK_BLOCKED("ขวางลิงก์อันตรายก่อนเปิด"),
    }

    private const val PREFS = "protection_stats"
    private const val MAX_PER_EVENT = 300
    private const val KEEP_MS = 120L * 24 * 3600 * 1000

    fun record(context: Context, event: Event, at: Long = System.currentTimeMillis()) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        synchronized(this) {
            val times = decode(p.getString(event.name, null)).filter { at - it < KEEP_MS } + at
            p.edit { putString(event.name, times.takeLast(MAX_PER_EVENT).joinToString(",")) }
        }
    }

    /** How many of each event happened in [from, to). Events that never happened are absent. */
    fun counts(context: Context, from: Long, to: Long = Long.MAX_VALUE): Map<Event, Int> {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Event.entries.associateWith { e -> decode(p.getString(e.name, null)).count { it in from until to } }
            .filterValues { it > 0 }
    }

    fun total(counts: Map<Event, Int>): Int = counts.values.sum()

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
    }

    internal fun decode(s: String?): List<Long> =
        s.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
}

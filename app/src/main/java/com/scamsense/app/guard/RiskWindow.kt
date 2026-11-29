package com.scamsense.app.guard

import android.content.Context
import androidx.core.content.edit

/**
 * "The user was just in contact with a likely scammer." Opened by a suspicious call or
 * message; while it is open, [TransferGuardService] warns if a banking app is opened.
 */
data class RiskWindow(
    val startedAt: Long,
    val until: Long,
    /** Caller number, or a short description of the message source. */
    val who: String,
    val dangerous: Boolean,
    val source: Source,
    /** What it was about ("แอบอ้างเป็นตำรวจ"), if known. */
    val scamType: String? = null,
    val smsSent: Boolean = false,
) {
    enum class Source(val label: String) {
        LIVE_CALL("สายที่ ScamSense ฟังแล้วเข้าข่ายมิจฉาชีพ"),
        UNKNOWN_CALL("สายจากเบอร์ที่ไม่รู้จัก"),
        MESSAGE("ข้อความที่เข้าข่ายหลอกลวง"),
    }

    fun isOpen(now: Long) = now < until

    companion object {
        const val DANGEROUS_MS = 30 * 60_000L
        const val SUSPICIOUS_MS = 20 * 60_000L

        /**
         * Combines a new event with the window already open. The stronger evidence wins
         * (a confirmed scam call is never downgraded by a later unknown call), and the
         * window lasts until the later of the two ends.
         */
        fun merge(old: RiskWindow?, new: RiskWindow, now: Long): RiskWindow {
            if (old == null || !old.isOpen(now)) return new
            val stronger = if (new.dangerous && !old.dangerous) new
            else if (old.dangerous && !new.dangerous) old
            else if (new.source.ordinal <= old.source.ordinal) new else old
            return stronger.copy(
                startedAt = minOf(old.startedAt, new.startedAt),
                until = maxOf(old.until, new.until),
                scamType = stronger.scamType ?: old.scamType ?: new.scamType,
                smsSent = old.smsSent,
            )
        }
    }
}

/** Persists the open [RiskWindow] (app-private prefs: survives the service being killed). */
object RiskWindows {
    private const val PREFS = "transfer_guard"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context, now: Long = System.currentTimeMillis()): RiskWindow? {
        val p = prefs(context)
        val until = p.getLong("until", 0L)
        if (until <= now) return null
        return RiskWindow(
            startedAt = p.getLong("startedAt", now),
            until = until,
            who = p.getString("who", "").orEmpty(),
            dangerous = p.getBoolean("dangerous", false),
            source = RiskWindow.Source.entries.firstOrNull { it.name == p.getString("source", null) } ?: RiskWindow.Source.UNKNOWN_CALL,
            scamType = p.getString("scamType", null),
            smsSent = p.getBoolean("smsSent", false),
        )
    }

    @Synchronized
    fun open(context: Context, w: RiskWindow, now: Long = System.currentTimeMillis()): RiskWindow {
        val merged = RiskWindow.merge(current(context, now), w, now)
        save(context, merged)
        return merged
    }

    fun save(context: Context, w: RiskWindow) {
        prefs(context).edit {
            putLong("startedAt", w.startedAt)
            putLong("until", w.until)
            putString("who", w.who)
            putBoolean("dangerous", w.dangerous)
            putString("source", w.source.name)
            putString("scamType", w.scamType)
            putBoolean("smsSent", w.smsSent)
        }
    }

    fun close(context: Context) {
        prefs(context).edit { putLong("until", 0L); putLong("snoozedUntil", 0L) }
    }

    /** "I checked, let me transfer": no warning until then. */
    fun snooze(context: Context, until: Long) { prefs(context).edit { putLong("snoozedUntil", until) } }

    fun snoozedUntil(context: Context): Long = prefs(context).getLong("snoozedUntil", 0L)
}

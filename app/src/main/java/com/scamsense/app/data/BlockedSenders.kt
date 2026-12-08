package com.scamsense.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * A message sender the user blocked from a scam-message warning. Android lets only the default
 * SMS app delete messages or use the phone's own block list, so OnTumMai hides the messaging
 * app's notification for every new message from this sender instead; the message itself stays
 * in the messaging app. [hidden] counts the messages hidden so far.
 */
data class BlockedSender(
    val app: String,
    val name: String,
    val addedAt: Long,
    val hidden: Int = 0,
    val lastHiddenAt: Long = 0L,
) {
    val key: String? get() = SenderBlock.key(app, name)
    val isPhone: Boolean get() = SenderBlock.isPhone(name)
}

object SenderBlock {
    /** Shortest number treated as a phone number; shorter digit strings are SMS short codes. */
    private const val PHONE_DIGITS = 9

    /** A sender shown as a phone number, not a name ("KBank") or a short code ("4545"). */
    fun isPhone(name: String): Boolean {
        val t = name.trim()
        return t.isNotEmpty() && t.all { it.isDigit() || it in "+-() ." } && t.count(Char::isDigit) >= PHONE_DIGITS
    }

    /**
     * Same sender however the app writes it: a phone number by its digits (08x / +668x /
     * dashes), a name in lower case without spaces. Per app, so a LINE friend is never hidden
     * because an SMS sender has the same name. Null when there is no sender to block.
     */
    fun key(app: String, name: String): String? {
        val n = name.trim()
        if (n.isEmpty()) return null
        val who = if (isPhone(n)) "tel:" + BlockList.key(n) else n.lowercase().filterNot(Char::isWhitespace)
        return "$app|$who"
    }

    fun find(list: List<BlockedSender>, app: String, name: String): BlockedSender? {
        val k = key(app, name) ?: return null
        return list.firstOrNull { it.key == k }
    }

    fun encode(list: List<BlockedSender>): JSONArray = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("app", it.app).put("name", it.name).put("at", it.addedAt)
                .put("hidden", it.hidden).put("last", it.lastHiddenAt))
        }
    }

    fun decode(a: JSONArray?, max: Int): List<BlockedSender> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").take(80)
            if (name.isBlank()) null
            else BlockedSender(o.optString("app").take(30), name, o.optLong("at"), o.optInt("hidden"), o.optLong("last"))
        }.takeLast(max)
    }
}

/**
 * [name] (from [app]) blocked: its notifications are hidden from now on. A sender that is a
 * phone number also goes on the call block list (official numbers are left off, as always).
 */
fun AppSettings.withBlockedSender(app: String, name: String, now: Long = System.currentTimeMillis()): AppSettings {
    val n = name.trim()
    val k = SenderBlock.key(app, n) ?: return this
    val base = if (SenderBlock.isPhone(n)) withBlocked(listOf(n), BlockSource.MESSAGE, now) else this
    if (base.blockedSenders.any { it.key == k }) return base
    return base.copy(blockedSenders = (base.blockedSenders + BlockedSender(app, n, now)).takeLast(SettingsRepository.MAX_LIST))
}

/** The sender unblocked (a number stays on the call block list until removed there). */
fun AppSettings.withoutBlockedSender(sender: BlockedSender): AppSettings {
    val k = sender.key
    return copy(blockedSenders = blockedSenders.filter { it.key != k })
}

/** Undo of [withoutBlockedSender], with its date and count. */
fun AppSettings.restoreBlockedSender(sender: BlockedSender): AppSettings {
    val k = sender.key
    if (blockedSenders.any { it.key == k }) return this
    return copy(blockedSenders = (blockedSenders + sender).takeLast(SettingsRepository.MAX_LIST))
}

/** One more message from the sender with [key] was hidden. */
fun AppSettings.withSenderHidden(key: String, now: Long = System.currentTimeMillis()): AppSettings =
    copy(blockedSenders = blockedSenders.map { if (it.key == key) it.copy(hidden = it.hidden + 1, lastHiddenAt = now) else it })

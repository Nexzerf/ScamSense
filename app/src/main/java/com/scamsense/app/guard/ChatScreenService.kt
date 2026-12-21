package com.scamsense.app.guard

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.edit
import com.scamsense.app.ScamSenseApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Reads the open screen of a chat app (LINE, Messenger, Telegram, WhatsApp, Viber, ...; only the apps
 * in [MessageText.CHAT_APPS]) and checks each message on it with [MessageCheck], the same check as
 * for notifications. It catches what notifications miss: a chat that is open while the scammer
 * writes, previews turned off, a long message cut short, and links shown in the chat app's own
 * browser. Text is checked on the phone; nothing on the screen is kept or sent (only links, cut
 * before "?", when online link checking is on). The screen is read a moment after it stops
 * changing, each text once, a few a minute at most.
 */
class ChatScreenService : AccessibilityService() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private var pending: Job? = null
    private val seen = ChatScreenText.Seen()
    private val rate = ChatScreenText.Rate()
    /** Texts waiting to be checked, one at a time; a new screen does not cancel a check under way. */
    private val queue = Channel<Pair<String, String>>(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val checks = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        checks.launch {
            for ((app, text) in queue) {
                val now = System.currentTimeMillis()
                val flagged = runCatching { MessageCheck.run(this@ChatScreenService, app, "", text, now) }.getOrNull()
                if (flagged != null) Warned(this@ChatScreenService).add(app, text, now)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // The app list lives in one place (MessageText); the XML only starts it.
        runCatching { serviceInfo = serviceInfo.apply { packageNames = MessageText.CHAT_APPS.toTypedArray() } }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg !in MessageText.CHAT_APPS) return
        pending?.cancel()
        pending = scope.launch {
            delay(SETTLE_MS)
            read(pkg)
        }
    }

    private suspend fun read(pkg: String) {
        val container = (application as ScamSenseApplication).container
        if (!container.settingsRepository.ensureLoaded().messageGuard) return
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        if (root.packageName?.toString() != pkg) return
        val nodes = ArrayList<ChatScreenText.Node>()
        collect(root, nodes, 0)
        val app = MessageText.appName(pkg, null) ?: return
        val warned = Warned(this)
        val now = System.currentTimeMillis()
        for (text in ChatScreenText.messages(nodes)) {
            if (seen.has(app, text)) continue
            if (warned.has(app, text, now)) { seen.add(app, text); continue }
            // Over the limit: left unmarked, so it is checked when the screen is read again.
            if (!rate.allow(now)) break
            seen.add(app, text)
            queue.trySend(app to text)
        }
    }

    private fun collect(n: AccessibilityNodeInfo, out: MutableList<ChatScreenText.Node>, depth: Int) {
        if (out.size >= MAX_NODES || depth > MAX_DEPTH) return
        val text = n.text?.toString()
        val desc = n.contentDescription?.toString()
        if (text != null || desc != null) out += ChatScreenText.Node(text, desc, n.isEditable)
        for (i in 0 until n.childCount) {
            val c = runCatching { n.getChild(i) }.getOrNull() ?: continue
            collect(c, out, depth + 1)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        scope.cancel()
        checks.cancel()
        queue.close()
        super.onDestroy()
    }

    /** Messages already warned about (7 days), so opening the same chat again does not warn again. */
    private class Warned(context: Context) {
        private val prefs = context.getSharedPreferences("chat_screen_warned", Context.MODE_PRIVATE)
        private fun key(app: String, text: String) = (app + '\u0000' + text).hashCode().toString(16)
        fun has(app: String, text: String, now: Long) = now - prefs.getLong(key(app, text), 0L) < KEEP_MS
        fun add(app: String, text: String, now: Long) = prefs.edit {
            putLong(key(app, text), now)
            prefs.all.filter { (it.value as? Long)?.let { at -> now - at >= KEEP_MS } == true }.keys.forEach { remove(it) }
        }
    }

    companion object {
        private const val SETTLE_MS = 900L
        private const val MAX_NODES = 600
        private const val MAX_DEPTH = 40
        private const val KEEP_MS = 7 * 24 * 60 * 60_000L

        fun component(context: Context) = ComponentName(context, ChatScreenService::class.java)

        /** Turned on in Settings > Accessibility. */
        fun isEnabled(context: Context): Boolean {
            val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val c = component(context)
            return on.split(':').any { ComponentName.unflattenFromString(it) == c }
        }

        /** Over the paired shell (no settings hunting, no "restricted setting" block). Blocking. */
        fun grant(context: Context): Boolean {
            if (isEnabled(context)) return true
            val shell = com.scamsense.app.livecall.adb.BuiltInShell
            if (!shell.isPaired(context) && !com.scamsense.app.livecall.HelperClient.isRunning(context)) return false
            val current = shell.runShell(context, "settings get secure enabled_accessibility_services")?.trim().orEmpty()
            val list = ChatScreenText.withService(current, component(context).flattenToString())
            val out = shell.runShell(context, "settings put secure enabled_accessibility_services '$list'; settings put secure accessibility_enabled 1")
            Thread.sleep(500)
            val ok = isEnabled(context)
            com.scamsense.app.livecall.adb.AdbLog.add("grant chat screen reading: '${out?.trim().orEmpty()}' -> $ok")
            return ok
        }

        fun settingsIntent() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    }
}

/** What on a chat screen is a message, for [ChatScreenService]. Pure, for tests. */
object ChatScreenText {

    data class Node(val text: String?, val description: String?, val editable: Boolean)

    /** Times, read receipts and the like that sit next to messages. */
    private val NOT_MESSAGE = Regex("^(\\d{1,2}[:.]\\d{2}( ?(น\\.|AM|PM|am|pm))?|อ่านแล้ว( \\d+)?|Read|Seen|Delivered|Sent|ส่งแล้ว|เมื่อวาน|วันนี้|Yesterday|Today)$")

    /**
     * The texts on screen worth checking, in screen order: not what the user is typing, at least
     * [MessageText.MIN_LENGTH] long, not a time or a read receipt, each once.
     */
    fun messages(nodes: List<Node>): List<String> = nodes.asSequence()
        .filter { !it.editable }
        .mapNotNull { (it.text?.takeIf { t -> t.isNotBlank() } ?: it.description)?.trim() }
        .filter { it.length >= MessageText.MIN_LENGTH && !NOT_MESSAGE.matches(it) }
        .map { it.take(MessageText.MAX_LENGTH) }
        .distinct()
        .toList()

    /** Each text once while the service runs (the last [max] remembered). */
    class Seen(private val max: Int = 2_000) {
        private val keys = LinkedHashSet<String>()
        private fun key(app: String, text: String) = app + '\u0000' + text
        @Synchronized fun has(app: String, text: String) = key(app, text) in keys
        @Synchronized fun add(app: String, text: String) {
            keys.add(key(app, text))
            while (keys.size > max) keys.remove(keys.first())
        }
    }

    /** At most [perMinute] checks a minute: a long chat history scrolled past is not checked all at once. */
    class Rate(private val perMinute: Int = 20) {
        private val times = ArrayDeque<Long>()
        @Synchronized
        fun allow(now: Long): Boolean {
            while (times.isNotEmpty() && now - times.first() >= 60_000) times.removeFirst()
            if (times.size >= perMinute) return false
            times.addLast(now)
            return true
        }
    }

    /** The enabled-services list with [component] added once ("null" or empty: just it). */
    fun withService(current: String, component: String): String {
        val list = current.split(':').map { it.trim() }.filter { it.isNotEmpty() && it != "null" }
        return (if (component in list) list else list + component).joinToString(":")
    }
}

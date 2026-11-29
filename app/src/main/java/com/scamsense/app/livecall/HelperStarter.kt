package com.scamsense.app.livecall

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.scamsense.app.livecall.adb.AdbLog
import com.scamsense.app.livecall.adb.BuiltInShell
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the shell helper running without the user doing anything: it is (re)started when
 * the app opens, when a call comes in, after a reboot or app update, and whenever Wi‑Fi
 * comes back (Wireless debugging, needed only to start it, works on Wi‑Fi only).
 */
object HelperStarter {

    private val busy = AtomicBoolean(false)

    private fun wanted(context: Context) =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            (BuiltInShell.isPaired(context) || ShizukuGate.status(context) == ShizukuGate.Status.READY)

    /** Blocking; returns true when the helper is up. */
    fun ensure(context: Context): Boolean {
        val app = context.applicationContext
        if (!wanted(app)) return false
        if (HelperClient.isRunning(app)) return true
        if (!busy.compareAndSet(false, true)) return false
        return try {
            val ok = BuiltInShell.startHelper(app) || ShellAudio.startHelperViaShizuku(app)
            AdbLog.add("helper auto-start: $ok")
            ok
        } finally {
            busy.set(false)
        }
    }

    /** Fire-and-forget [ensure]. */
    fun ensureAsync(context: Context) {
        val app = context.applicationContext
        Thread({ runCatching { ensure(app) } }, "helper-start").apply { isDaemon = true; start() }
    }

    /** Ask Android to wake us whenever Wi‑Fi connects (works even when the app is not running). */
    fun watchWifi(context: Context) {
        if (!wanted(context)) return
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        runCatching { cm.registerNetworkCallback(request, wifiIntent(context)) }
            .onFailure { AdbLog.add("wifi watch: ${it.javaClass.simpleName}") }
    }

    private fun wifiIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 31, Intent(context, HelperTriggerReceiver::class.java).setAction(ACTION_WIFI),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE, // the system adds the network to the intent
    )

    const val ACTION_WIFI = "com.scamsense.app.helper.WIFI"
}

/** Boot / app update / Wi‑Fi connected → make sure the helper runs. */
class HelperTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> HelperStarter.watchWifi(context)
            HelperStarter.ACTION_WIFI -> Unit
            else -> return
        }
        val pending = goAsync()
        Thread({
            try {
                // Give Wi‑Fi / adbd a moment after boot.
                if (intent.action == Intent.ACTION_BOOT_COMPLETED) Thread.sleep(8_000)
                runCatching { HelperStarter.ensure(context) }
            } finally {
                pending.finish()
            }
        }, "helper-trigger").start()
    }
}

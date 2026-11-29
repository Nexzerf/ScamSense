package com.scamsense.app.livecall.adb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import io.github.muntashirakon.adb.android.AdbMdns
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.InputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * "Built-in mode": ScamSense talks to the phone's own ADB daemon (Wireless debugging) itself,
 * so no separate Shizuku app is needed. The user pairs once with the 6-digit code; ScamSense
 * keeps its own key, so later connections need no user action.
 *
 * Every step writes to [AdbLog] (and logcat tag SS:Adb) so failures on real phones can be
 * diagnosed from a screenshot or `adb logcat`.
 */
object BuiltInShell {

    private const val PREFS = "builtin_shell"
    private const val KEY_PAIRED = "paired"
    private const val KEY_PORT = "last_port"
    private const val KEY_GRANT_BLOCKED = "secure_settings_grant_blocked"
    private const val KEY_PAIRING_LOST = "pairing_lost"
    private const val LOCALHOST = "127.0.0.1"

    @Volatile private var manager: Manager? = null
    private val lock = Any()

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun isPaired(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PAIRED, false)

    /** Granted once over ADB after pairing: lets ScamSense switch Wireless debugging on by itself. */
    /** Why the last attempt to reach adbd stopped short (for a precise hint on screen). */
    enum class Blocker { NONE, NO_WIFI, WIRELESS_DEBUGGING_OFF, NOT_FOUND, UNPAIRED }

    /**
     * The phone stopped trusting our key (its paired-devices list was cleared, or debugging
     * authorisations were revoked). The app then shows "pair again" instead of "paired".
     */
    fun pairingLost(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PAIRING_LOST, false)

    private fun markPairingLost(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_PAIRED, false); putBoolean(KEY_PAIRING_LOST, true) }
        PairingService.reset()
        lastBlocker = Blocker.UNPAIRED
        AdbLog.add("connect: the phone no longer accepts this pairing (removed from paired devices) - pair again")
    }

    /** Some phones let apps read the Wireless debugging port; saves a slow scan. */
    @android.annotation.SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun tlsPortProperty(): Int? = runCatching {
        val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
        (get.invoke(null, "service.adb.tls.port") as? String)?.trim()?.toIntOrNull()?.takeIf { it in 1024..65535 }
    }.getOrNull()

    @Volatile var lastBlocker: Blocker = Blocker.NONE
        private set

    /**
     * The phone refused `pm grant WRITE_SECURE_SETTINGS` (ColorOS / realme UI do unless
     * "Disable permission monitoring" is on in Developer options).
     */
    fun grantBlocked(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_GRANT_BLOCKED, false) &&
            !canToggleWirelessDebugging(context)

    /**
     * Lets ScamSense switch Wireless debugging back on by itself after reboots. Retried
     * whenever a shell is available, because the user may enable "Disable permission
     * monitoring" later.
     */
    fun ensureSecureSettingsGrant(context: Context): Boolean {
        val app = context.applicationContext
        if (canToggleWirelessDebugging(app)) return true
        val out = runShell(app, "pm grant ${app.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}")
        val ok = canToggleWirelessDebugging(app)
        AdbLog.add("grant WRITE_SECURE_SETTINGS: '${out?.trim()?.take(160).orEmpty()}' -> $ok")
        if (out != null) app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_GRANT_BLOCKED, !ok) }
        return ok
    }

    fun canToggleWirelessDebugging(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Creates (or loads) ScamSense's ADB key and certificate. Exposed for tests. */
    internal fun prepareKeys(context: Context): Boolean =
        runCatching { managerFor(context.applicationContext) }.onFailure { AdbLog.add("keys: ${it.javaClass.simpleName} ${it.message}") }.isSuccess

    /** Drops the in-memory connection (tests, or after the key files changed). */
    internal fun resetConnection() = synchronized(lock) { runCatching { manager?.close() }; manager = null }

    /**
     * The port shown on the Wireless debugging page ("IP address & Port", after ':').
     * Saved so the next connection tries it first; used when automatic discovery is slow.
     */
    fun setConnectPort(context: Context, port: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(KEY_PORT, port) }
        synchronized(lock) { runCatching { manager?.disconnect() } }
        AdbLog.add("connect port set by user: $port")
    }

    fun savedConnectPort(context: Context): Int? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_PORT, -1).takeIf { it > 0 }

    fun forget(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
        synchronized(lock) { runCatching { manager?.close() }; manager = null }
        PairingService.reset()
        AdbLog.add("forgot pairing")
    }

    // ------------------------------------------------------------------ pairing

    sealed interface Result {
        data object Ok : Result
        data class Failed(val reason: String, val userMessage: String) : Result
    }

    /** What the user typed: the 6-digit code, optionally with the pairing port shown in the dialog. */
    data class PairingInput(val code: String, val port: Int?)

    /**
     * Accepts "123456", "123456 41235", "41235 123456" or "192.168.1.5:41235 123456".
     * The 6-digit group is the code; a 4–5 digit group (or the number after ':') is the port.
     */
    fun parsePairingInput(raw: String): PairingInput? {
        val afterColon = Regex(":(\\d{4,5})").find(raw)?.groupValues?.get(1)?.toIntOrNull()
        val withoutIp = raw.replace(Regex("\\d{1,3}(\\.\\d{1,3}){3}"), " ")
        val groups = Regex("\\d+").findAll(withoutIp).map { it.value }.toList()
        val code = groups.firstOrNull { it.length == 6 } ?: return null
        val port = afterColon ?: groups.firstOrNull { it != code && it.length in 4..5 }?.toIntOrNull()
        return PairingInput(code, port?.takeIf { it in 1024..65535 })
    }

    /** Pairs with the code shown in Settings → Wireless debugging → Pair with pairing code, then sets up. Blocking. */
    fun pairAndSetup(context: Context, code: String): Result {
        val app = context.applicationContext
        AdbLog.add("pair: start (Android ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL})")
        if (!isSupported()) return fail("api", "ต้องใช้ Android 11 ขึ้นไป")
        val input = parsePairingInput(code) ?: return fail("code-format", "รหัสจับคู่ต้องเป็นตัวเลข 6 หลัก")
        val digits = input.code
        if (!onWifi(app)) return fail("no-wifi", "ต้องต่อ Wi‑Fi ก่อน (การแก้ไขข้อบกพร่องแบบไร้สายใช้ได้เฉพาะบน Wi‑Fi)")

        val mgr = runCatching { managerFor(app) }.getOrElse { return fail("keys: ${it.javaClass.simpleName}", "สร้างกุญแจไม่สำเร็จ") }
        val hosts = candidateHosts(app)
        AdbLog.add("pair: hosts $hosts, typed port ${input.port ?: "-"}")
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tried = HashSet<Pair<String, Int>>()
        var paired = false
        // The pairing server listens on the Wi‑Fi address; try it before loopback.
        val ordered = hosts.sortedBy { it == LOCALHOST }
        fun tryPair(host: String, port: Int): Boolean {
            if (!tried.add(host to port)) return false
            val ok = withTimeout(10_000) { mgr.pair(host, port, digits) }
            AdbLog.add("pair: $host:$port -> ${ok ?: "failed"}")
            if (ok != true && lastError?.contains("SSLHandshake") == true) {
                // A TLS port that is not the pairing server is very likely adbd's connect port.
                prefs.edit { putInt(KEY_PORT, port) }
            }
            return ok == true
        }
        // 1) the port the user typed (shown in the pairing dialog)
        input.port?.let { p -> paired = ordered.any { tryPair(it, p) } }
        // 2) mDNS
        if (!paired) {
            val mdnsPort = mdnsPort(app, AdbMdns.SERVICE_TYPE_TLS_PAIRING, 3_000)
            AdbLog.add("pair: mDNS pairing port = ${mdnsPort ?: "not found"}")
            if (mdnsPort != null) paired = ordered.any { tryPair(it, mdnsPort) }
        }
        // 3) scan this phone's own addresses
        if (!paired) {
            outer@ for (h in ordered) for (p in scanOpenPorts(h)) if (tryPair(h, p)) { paired = true; break@outer }
        }
        if (!paired && tried.isEmpty()) {
            return fail("pair-port", "ไม่พบหน้าต่างจับคู่ ให้เปิด \"จับคู่อุปกรณ์ด้วยรหัสจับคู่\" ค้างไว้ แล้วใส่รหัสพร้อมเลขพอร์ต")
        }
        if (!paired) return fail("pair", "จับคู่ไม่สำเร็จ ลองใส่รหัสพร้อมเลขพอร์ตจากหน้าต่างจับคู่ เช่น 123456 41235 (รหัสเปลี่ยนทุกครั้งที่เปิดหน้าต่าง)")
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_PAIRED, true); putBoolean(KEY_PAIRING_LOST, false) }

        // Pairing dialog closes after success; give adbd a moment before connecting.
        Thread.sleep(800)
        if (!connect(app)) return fail("connect-after-pair", "จับคู่แล้ว แต่เชื่อมต่อไม่สำเร็จ ลองกด \"ทดสอบการฟัง\" อีกครั้ง")
        ensureSecureSettingsGrant(app)
        grantAnswerCalls(app)
        grantOverlay(app)
        // Start the long-lived helper now, while Wireless debugging is surely on.
        startHelper(app)
        AdbLog.add("whoami: ${runShell(app, "id")?.trim()}")
        return Result.Ok
    }

    // ------------------------------------------------------------------ connect / run

    /** Connects (reusing a live connection). Turns Wireless debugging on first if allowed. Blocking. */
    fun connect(context: Context): Boolean = synchronized(lock) {
        val app = context.applicationContext
        val mgr = runCatching { managerFor(app) }.getOrElse { AdbLog.add("connect: keys ${it.javaClass.simpleName}"); return false }
        if (mgr.isConnected) return true
        if (!ensureWirelessDebugging(app)) return false

        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hosts = candidateHosts(app)
        val tried = HashSet<Pair<String, Int>>()
        var lost = false
        fun attempt(host: String, port: Int): Boolean {
            if (lost || !tried.add(host to port)) return false
            val ok = withTimeout(8_000) {
                mgr.setTimeout(6, TimeUnit.SECONDS)
                mgr.connect(host, port)
                mgr.isConnected
            }
            AdbLog.add("connect: $host:$port -> ${ok ?: "timeout"}")
            if (ok == true) { prefs.edit { putInt(KEY_PORT, port) }; return true }
            runCatching { mgr.disconnect() }
            // adbd itself answered "pairing required": our key is no longer trusted.
            val err = lastError.orEmpty()
            if ("AdbPairingRequired" in err || "AdbAuthenticationFailed" in err) { lost = true; markPairingLost(app) }
            return false
        }

        tlsPortProperty()?.let { p -> AdbLog.add("connect: port from system = $p"); if (attempt(LOCALHOST, p)) return true }
        val cached = prefs.getInt(KEY_PORT, -1)
        if (cached > 0 && hosts.any { attempt(it, cached) }) return true
        if (lost) return false
        val mdns = mdnsPort(app, AdbMdns.SERVICE_TYPE_TLS_CONNECT, 6_000)
        AdbLog.add("connect: mDNS port = ${mdns ?: "not found"}")
        if (mdns != null && hosts.any { attempt(it, mdns) }) return true
        // adbd answers on loopback; scan the range it usually picks first and try each open
        // port as soon as its slice is done (scanning all 35k ports took >40 s on a slow phone).
        for ((from, to) in listOf(36_000 to 46_999, 30_000 to 35_999, 47_000 to 65_535)) {
            for (p in scanOpenPorts(LOCALHOST, from, to)) { if (attempt(LOCALHOST, p)) return true; if (lost) return false }
        }
        if (lost) return false
        lastBlocker = Blocker.NOT_FOUND
        AdbLog.add("connect: no adb port answered")
        false
    }

    /** Opens `exec:` (binary-clean stdout, no terminal). Caller closes the stream. */
    fun exec(context: Context, command: String, service: String = "exec"): AdbStream? {
        if (!connect(context)) return null
        return synchronized(lock) {
            runCatching { manager?.openStream("$service:$command") }
                .onFailure { AdbLog.add("exec failed: ${it.javaClass.simpleName} ${it.message}") }
                .getOrNull()
        }
    }

    /**
     * Runs a short shell command and returns its output (null if it could not run).
     * Goes through the long-lived helper when it is up (no ADB connection needed).
     */
    fun runShell(context: Context, command: String, timeoutMs: Long = 8_000): String? {
        com.scamsense.app.livecall.HelperClient.run(context, command, timeoutMs.toInt())?.let { return it }
        return adbShell(context, command, timeoutMs)
    }

    private val helperLock = Any()

    /**
     * Starts the long-lived shell helper (see ShellDaemon) over ADB if it is not already
     * running this app version. After that, calls need neither Wireless debugging nor its
     * port until the phone restarts. Blocking (seconds).
     */
    fun startHelper(context: Context): Boolean = synchronized(helperLock) {
        val app = context.applicationContext
        val client = com.scamsense.app.livecall.HelperClient
        val running = client.version(app)
        if (running == com.scamsense.app.BuildConfig.VERSION_CODE) { lastBlocker = Blocker.NONE; return true }
        if (running != null) { AdbLog.add("helper: replacing version $running"); client.quit(app); Thread.sleep(400) }
        if (!isPaired(app)) return false
        val apk = app.applicationInfo.sourceDir; val uid = app.applicationInfo.uid
        val ver = com.scamsense.app.BuildConfig.VERSION_CODE; val token = client.token(app)
        // The phone may kill what a finished ADB command left behind, so: keep the command open
        // until the helper is up (it then answers while the command still runs), try the
        // terminal "shell:" service Shizuku uses, then nohup. The first that sticks wins.
        val attempts = listOf(Triple("exec", "setsid", 6), Triple("shell", "setsid", 6), Triple("exec", "nohup", 6))
        for ((service, detach, hold) in attempts) {
            val cmd = client.startCommand(apk, uid, ver, token, detach, hold) ?: return false
            val label = "$service/$detach"
            var upDuringHold = false
            val waiter = Thread {
                repeat(hold * 4 + 8) { if (!upDuringHold) { Thread.sleep(250); if (client.isRunning(app)) upDuringHold = true } }
            }.apply { isDaemon = true; start() }
            val out = adbShell(app, cmd, (hold + 8) * 1_000L, service)
            // A null result can also be a stream that never reported its end: check anyway.
            if (out == null && !connect(app)) { AdbLog.add("helper: did not start (no adb connection)"); return false }
            waiter.join(2_000)
            // Still alive after the command ended?
            repeat(16) {
                Thread.sleep(250)
                if (client.isRunning(app)) {
                    AdbLog.add("helper: started ($label)")
                    lastBlocker = Blocker.NONE
                    // Shell is at hand: also make sure we can re-enable Wireless debugging after reboots.
                    ensureSecureSettingsGrant(app)
                    return true
                }
            }
            val logHead = adbShell(app, "head -c 240 ${com.scamsense.app.livecall.HelperClient.LOG} 2>&1 | tr '\\n' ' '", 5_000)?.trim().orEmpty()
            AdbLog.add("helper: did not stay with $label (up while command open: $upDuringHold; log: ${logHead.ifEmpty { "empty" }.take(140)})")
        }
        // Why: the helper's own output, whether it runs, a short foreground run and the crash log.
        val probe = client.probeCommand(apk, uid, ver, token)?.let { adbShell(app, it, 15_000) }
        if (probe == null) AdbLog.add("helper log: (no adb shell)")
        else probe.lines().filter { it.isNotBlank() }.take(16).ifEmpty { listOf("(empty)") }
            .forEach { AdbLog.add("helper log: ${it.trim().take(180)}") }
        return false
    }

    private fun adbShell(context: Context, command: String, timeoutMs: Long, service: String = "exec"): String? {
        val stream = exec(context, command, service) ?: return null
        return withTimeout(timeoutMs) {
            stream.use { s ->
                // libadb ends a finished command with IOException("Stream closed.") rather than
                // -1, so collect what arrived and treat that exception as end of output.
                val input = s.openInputStream()
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(4096)
                try {
                    while (true) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                } catch (_: java.io.IOException) { }
                out.toString(Charsets.UTF_8.name())
            }
        }
    }

    /** Runtime permission that lets ScamSense end a call through TelecomManager; granted over ADB. */
    fun grantAnswerCalls(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) return
        val out = runShell(context, "pm grant ${context.packageName} ${Manifest.permission.ANSWER_PHONE_CALLS}")
        AdbLog.add("grant ANSWER_PHONE_CALLS: '${out?.trim().orEmpty()}' -> " +
            "${ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED}")
    }

    /**
     * "Display over other apps" (+ full-screen intents on Android 14+) via app-ops, so the
     * scam warning can open over the call screen. Returns true when it is now allowed.
     */
    fun grantOverlay(context: Context): Boolean {
        if (com.scamsense.app.livecall.ScamAlert.canShowOnTop(context)) return true
        val pkg = context.packageName
        val out = runShell(context, "appops set $pkg SYSTEM_ALERT_WINDOW allow" +
            if (Build.VERSION.SDK_INT >= 34) "; appops set $pkg USE_FULL_SCREEN_INTENT allow" else "")
        val ok = com.scamsense.app.livecall.ScamAlert.canShowOnTop(context)
        AdbLog.add("grant overlay: '${out?.trim().orEmpty()}' -> $ok")
        return ok
    }

    // ------------------------------------------------------------------ wireless debugging

    private fun ensureWirelessDebugging(context: Context): Boolean {
        val cr = context.contentResolver
        val on = Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1
        if (on) return true
        if (!onWifi(context)) { lastBlocker = Blocker.NO_WIFI; AdbLog.add("wireless debugging off and no Wi-Fi"); return false }
        if (!canToggleWirelessDebugging(context)) {
            lastBlocker = Blocker.WIRELESS_DEBUGGING_OFF
            AdbLog.add("wireless debugging is off and cannot be switched on (no WRITE_SECURE_SETTINGS)")
            return false
        }
        val ok = runCatching {
            Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
            Settings.Global.putInt(cr, "adb_wifi_enabled", 1)
        }.getOrDefault(false)
        AdbLog.add("switched wireless debugging on: $ok")
        if (!ok) return false
        // adbd needs a moment to start listening.
        repeat(12) {
            Thread.sleep(500)
            if (Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1 && it >= 2) return true
        }
        return Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1
    }

    @Suppress("DEPRECATION") // allNetworks: still the simplest check across API 23–35
    fun onWifi(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.allNetworks.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    // ------------------------------------------------------------------ discovery

    private fun mdnsPort(context: Context, type: String, timeoutMs: Long): Int? {
        val latch = CountDownLatch(1)
        var found: Int? = null
        val mdns = runCatching {
            AdbMdns(context, type) { _, port -> if (port > 0) { found = port; latch.countDown() } }.also { it.start() }
        }.getOrNull() ?: return null
        try { latch.await(timeoutMs, TimeUnit.MILLISECONDS) } finally { runCatching { mdns.stop() } }
        return found
    }

    /**
     * Loopback plus this phone's own IPv4 addresses (Wi‑Fi first). adbd's connect port answers
     * on loopback, but the pairing server may listen only on the Wi‑Fi address. (libadb's
     * getHostIpAddress() returns loopback, so interfaces are listed directly.)
     */
    private fun candidateHosts(@Suppress("UNUSED_PARAMETER") context: Context): List<String> {
        val own = runCatching {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<java.net.Inet4Address>()
                .map { it.hostAddress.orEmpty() }
                .filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        return (listOf(LOCALHOST) + own).distinct()
    }

    /**
     * Fallback when mDNS discovery fails (seen on ColorOS): try every port in the range
     * adbd picks from, on this phone only. ~35k local connects across 64 threads takes a
     * second or two; closed ports are refused immediately.
     */
    fun scanOpenPorts(host: String, from: Int = 30_000, to: Int = 65_535): List<Int> {
        val started = System.currentTimeMillis()
        AdbLog.add("scan $host: ports $from-$to …")
        val pool = Executors.newFixedThreadPool(192)
        val open = java.util.concurrent.ConcurrentLinkedQueue<Int>()
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return emptyList()
        val step = 256
        var p = from
        while (p <= to) {
            val a = p
            val b = minOf(p + step - 1, to)
            pool.execute {
                for (port in a..b) {
                    runCatching { Socket().use { it.connect(InetSocketAddress(addr, port), 60); open += port } }
                }
            }
            p += step
        }
        pool.shutdown()
        val finished = pool.awaitTermination(40, TimeUnit.SECONDS)
        if (!finished) pool.shutdownNow()
        val ports = open.sorted()
        AdbLog.add("scan $host: ${ports.size} open in ${System.currentTimeMillis() - started} ms${if (finished) "" else " (partial)"} ${ports.take(10)}")
        return ports
    }

    // ------------------------------------------------------------------ keys

    private fun managerFor(context: Context): Manager = synchronized(lock) {
        manager ?: Manager(context).also { manager = it }
    }

    private class Manager(context: Context) : AbsAdbConnectionManager() {
        private val key: PrivateKey
        private val cert: Certificate

        init {
            api = Build.VERSION.SDK_INT
            isThrowOnUnauthorised = true // key is known after pairing; never wait on a prompt
            val dir = File(context.noBackupFilesDir, "adb").apply { mkdirs() }
            val keyFile = File(dir, "key.pk8")
            val certFile = File(dir, "cert.der")
            if (keyFile.exists() && certFile.exists()) {
                key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
                cert = certFile.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
            } else {
                val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }
                val pair = kpg.generateKeyPair()
                val name = X500Name("CN=ScamSense")
                val now = System.currentTimeMillis()
                val builder = JcaX509v3CertificateBuilder(
                    name, BigInteger.valueOf(SecureRandom().nextLong() and Long.MAX_VALUE),
                    Date(now - 86_400_000L), Date(now + 30L * 365 * 86_400_000L), name, pair.public,
                )
                val signer = JcaContentSignerBuilder("SHA256withRSA").build(pair.private)
                key = pair.private
                cert = JcaX509CertificateConverter().getCertificate(builder.build(signer))
                keyFile.writeBytes(key.encoded)
                certFile.writeBytes(cert.encoded)
                AdbLog.add("generated new ADB key")
            }
        }

        override fun getPrivateKey(): PrivateKey = key
        override fun getCertificate(): Certificate = cert
        override fun getDeviceName(): String = "ScamSense"
    }

    // ------------------------------------------------------------------ helpers

    private fun fail(reason: String, message: String): Result.Failed {
        AdbLog.add("FAILED: $reason")
        return Result.Failed(reason, message)
    }

    /** Runs [block] on a worker with a hard deadline (libadb has no timeout for every step). */
    @Volatile private var lastError: String? = null

    private fun <T> withTimeout(ms: Long, block: () -> T): T? {
        val ex = Executors.newSingleThreadExecutor()
        lastError = null
        return try {
            ex.submit<T> { block() }.get(ms, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            val cause = (e.cause ?: e)
            lastError = if (e is java.util.concurrent.TimeoutException) "timeout" else "${cause.javaClass.simpleName}: ${cause.message?.take(120)}"
            AdbLog.add("  error: $lastError")
            null
        } finally {
            ex.shutdownNow()
        }
    }
}

/** In-memory diagnostic log (last 300 lines), also mirrored to logcat as SS:Adb. */
object AdbLog {
    private val lines = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun add(line: String) {
        Log.w("SS:Adb", line)
        lines.addLast("${fmt.format(Date())} $line")
        while (lines.size > 300) lines.removeFirst()
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")
}

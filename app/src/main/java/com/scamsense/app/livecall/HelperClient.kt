package com.scamsense.app.livecall

import android.content.Context
import androidx.core.content.edit
import com.scamsense.app.BuildConfig
import com.scamsense.app.livecall.shell.HelperProtocol
import com.scamsense.app.livecall.shell.ShellDaemon
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Talks to the long-lived shell helper ([ShellDaemon]) over 127.0.0.1 with a per-install
 * secret token.
 * When the helper is up, nothing else (Wireless debugging, ports, Wi‑Fi) is needed.
 */
object HelperClient {

    @Volatile private var lastPort = -1

    /** Secret shared with the helper; kept in no-backup app storage. */
    @Synchronized
    fun token(context: Context): String {
        val prefs = context.getSharedPreferences("helper", Context.MODE_PRIVATE)
        prefs.getString("token", null)?.let { return it }
        val bytes = ByteArray(24).also { java.security.SecureRandom().nextBytes(it) }
        val t = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit { putString("token", t) }
        return t
    }

    private fun connect(port: Int, timeoutMs: Int): Socket? = runCatching {
        Socket().apply {
            connect(InetSocketAddress("127.0.0.1", port), 300)
            soTimeout = timeoutMs
        }
    }.getOrNull()

    /** Opens a connection and sends one request; returns the socket positioned after it. */
    private fun request(context: Context, line: String, timeoutMs: Int, port: Int): Socket? {
        val s = connect(port, timeoutMs) ?: return null
        return runCatching { s.getOutputStream().write("${token(context)} $line\n".toByteArray()); s }
            .getOrElse { runCatching { s.close() }; null }
    }

    /** Port of the helper answering our token, and its version. */
    private fun find(context: Context): Pair<Int, Int>? {
        val ports = ShellDaemon.ports(context.applicationInfo.uid)
        val order = (listOf(lastPort).filter { it in ports } + ports).distinct()
        for (p in order) {
            val s = request(context, "PING", 1_000, p) ?: continue
            val v = try {
                readLine(s.getInputStream())?.takeIf { it.startsWith("OK ") }?.removePrefix("OK ")?.trim()?.toIntOrNull()
            } catch (_: Exception) { null } finally { runCatching { s.close() } }
            if (v != null) { lastPort = p; return p to v }
        }
        return null
    }

    /** Version of the running helper, or null when none is running. */
    fun version(context: Context): Int? = find(context)?.second

    /** A helper from this exact app version is running. */
    fun isRunning(context: Context): Boolean = version(context) == BuildConfig.VERSION_CODE

    /** Asks an outdated helper (from before an app update) to exit. */
    fun quit(context: Context) {
        val (port, _) = find(context) ?: return
        val s = request(context, "QUIT", 1_500, port) ?: return
        runCatching { readLine(s.getInputStream()) }
        runCatching { s.close() }
    }

    /** Runs a shell command as the shell user; null if the helper is not running. */
    fun run(context: Context, command: String, timeoutMs: Int = 10_000): String? {
        val line = HelperProtocol.shell(command) ?: return null
        val (port, v) = find(context) ?: return null
        if (v != BuildConfig.VERSION_CODE) return null
        val s = request(context, line, timeoutMs, port) ?: return null
        return try {
            s.getInputStream().readBytes().toString(Charsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { s.close() }
        }
    }

    /** Opens call (or mic) audio through the helper. */
    fun openAudio(context: Context, source: Int, rate: Int): ShellAudio.Opened {
        val (port, v) = find(context) ?: return ShellAudio.Opened.Failed("helper-not-running")
        if (v != BuildConfig.VERSION_CODE) return ShellAudio.Opened.Failed("helper-old-version")
        val s = request(context, HelperProtocol.audio(source, rate), 30_000, port) ?: return ShellAudio.Opened.Failed("helper-socket")
        return try {
            val input = s.getInputStream()
            val header = readLine(input)
            if (header != null && header.startsWith("OK ")) {
                s.soTimeout = 0 // PCM flows continuously from here on
                ShellAudio.Opened.Ok(ShellAudio.Stream(input, header.removePrefix("OK ").trim().toIntOrNull() ?: source, "helper") {
                    runCatching { s.shutdownInput() }
                    runCatching { s.close() }
                })
            } else {
                runCatching { s.close() }
                ShellAudio.Opened.Failed(header?.removePrefix("ERR ")?.trim()?.ifBlank { null } ?: "helper-timeout")
            }
        } catch (e: Exception) {
            runCatching { s.close() }
            ShellAudio.Opened.Failed("helper-${e.javaClass.simpleName}")
        }
    }

    /**
     * Shell command that starts the helper detached from the ADB session (new session via
     * setsid when the phone has it), so it outlives Wireless debugging being switched off.
     */
    /**
     * [detach] = "setsid" (new session, first choice) or "nohup" (ignore hang-up; fallback for
     * phones where the setsid start does not survive the ADB command ending).
     */
    fun startCommand(apk: String, appUid: Int, version: Int, token: String, detach: String = "setsid", holdSeconds: Int = 0): String? {
        if ('\'' in apk || !token.all { it.isLetterOrDigit() } || detach !in setOf("setsid", "nohup") || holdSeconds !in 0..30) return null
        // CLASSPATH must be exported: as a "VAR=value" prefix it only works as the first word,
        // and setsid/nohup in front would try to run "CLASSPATH=..." as a program.
        // holdSeconds keeps the ADB command open while the helper starts up.
        return "export CLASSPATH='$apk'; cd /data/local/tmp; " +
            "( $detach ${launch(appUid, version, token)} </dev/null >$LOG 2>&1 & ) ; " +
            (if (holdSeconds > 0) "sleep $holdSeconds; " else "") + "echo started"
    }

    private fun launch(appUid: Int, version: Int, token: String) =
        "/system/bin/app_process /system/bin --nice-name=scamsense_shell ${ShellDaemon::class.java.name} $appUid $version $token"

    /**
     * Diagnostics when the helper does not come up: its log file, whether it runs, a
     * 4-second foreground run (shows its output or crash directly) and the crash log.
     */
    fun probeCommand(apk: String, appUid: Int, version: Int, token: String): String? {
        if ('\'' in apk || !token.all { it.isLetterOrDigit() }) return null
        return "echo \"logfile: \$(ls -l $LOG 2>&1)\"; tail -n 4 $LOG 2>&1; " +
            "echo \"pid: \$(pidof scamsense_shell || echo none)\"; " +
            "export CLASSPATH='$apk'; timeout 4 ${launch(appUid, version, token)} 2>&1 | head -n 6; echo \"probe exit: \$?\"; " +
            "logcat -d -b crash -t 40 2>/dev/null | grep -i -A2 -E 'scamsense|ShellDaemon' | tail -n 6"
    }

    /** The helper's own output (start-up errors); readable over ADB for the connection log. */
    const val LOG = "/data/local/tmp/scamsense_helper.log"

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 200) {
            val c = input.read()
            if (c < 0) return sb.toString().ifEmpty { null }
            if (c == '\n'.code) return sb.toString()
            sb.append(c.toChar())
        }
        return sb.toString()
    }
}

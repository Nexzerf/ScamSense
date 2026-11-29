package com.scamsense.app.livecall.shell

import android.os.Looper
import androidx.annotation.Keep
import java.io.BufferedOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference
import kotlin.system.exitProcess

/**
 * Long-lived shell-uid helper, the same idea as Shizuku's server: started once over ADB
 * (`app_process … ShellDaemon <appUid> <version>`), it keeps running until the phone
 * reboots, so a call never has to wait for Wireless debugging or hunt for its port.
 *
 * It listens on 127.0.0.1 only (a port derived from the app uid, see [ports]) and answers
 * only requests that start with the per-install secret token the app passed when starting
 * it (other apps cannot read a shell process's arguments). One request per connection,
 * `<token> <request>`:
 *  - `PING`                 -> `OK <version>`
 *  - `AUDIO <source> <rate>`-> `OK <source>` / `ERR <reason>`, then raw PCM until the app closes
 *  - `SH <command>`         -> the command's output (stdout + stderr), then close
 *  - `QUIT`                 -> exits (used after an app update)
 * Nothing is written to storage.
 */
@Keep
object ShellDaemon {

    /** Candidate ports (loopback only), derived from the app uid so app and helper agree. */
    fun ports(appUid: Int): IntRange { val base = 47_000 + (appUid % 1_000) * 10; return base until base + 6 }

    @Keep
    @JvmStatic
    fun main(args: Array<String>) {
        System.err.println("scamsense helper: starting (pid ${android.os.Process.myPid()}, ${args.size} args)")
        val appUid = args.getOrNull(0)?.toIntOrNull() ?: exitProcess(64)
        val version = args.getOrNull(1)?.toIntOrNull() ?: 0
        val token = args.getOrNull(2)?.takeIf { it.length >= 16 } ?: exitProcess(64)
        val loopback = InetAddress.getByName("127.0.0.1")
        val server = ports(appUid).firstNotNullOfOrNull { port ->
            runCatching { ServerSocket(port, 8, loopback) }.getOrNull()
        } ?: run { System.err.println("scamsense helper: no free port in ${ports(appUid)}"); exitProcess(3) }
        System.err.println("scamsense helper: version $version listening on 127.0.0.1:${server.localPort}")
        @Suppress("DEPRECATION") // app_process has no ActivityThread; a main looper is still needed
        runCatching { if (Looper.getMainLooper() == null) Looper.prepareMainLooper() }
        ShellApplication.install()

        val capture = AtomicReference<Socket?>(null)
        while (true) {
            val sock = runCatching { server.accept() }.getOrNull() ?: continue
            Thread({ serve(sock, token, version, capture) }, "client").apply { isDaemon = true; start() }
        }
    }

    private fun serve(sock: Socket, token: String, version: Int, capture: AtomicReference<Socket?>) {
        try {
            sock.soTimeout = 5_000 // for the request line only
            val line = readLine(sock.inputStream) ?: return
            if (!line.startsWith("$token ")) return // not our app: say nothing
            sock.soTimeout = 0
            val out = BufferedOutputStream(sock.getOutputStream(), 8_192)
            fun reply(line: String) { out.write((line + "\n").toByteArray()); out.flush() }
            val cmd = HelperProtocol.parse(line.removePrefix("$token ")) ?: run { reply("ERR bad-request"); return }
            when (cmd) {
                is HelperProtocol.Command.Ping -> reply("OK $version")
                is HelperProtocol.Command.Quit -> { reply("OK"); sock.close(); exitProcess(0) }
                is HelperProtocol.Command.Shell -> {
                    val p = ProcessBuilder("sh", "-c", cmd.command).redirectErrorStream(true).start()
                    p.outputStream.close()
                    val reader = Thread { runCatching { p.inputStream.copyTo(out); out.flush() } }.apply { start() }
                    val killer = Thread { runCatching { Thread.sleep(cmd.timeoutMs); p.destroy() } }.apply { isDaemon = true; start() }
                    runCatching { p.waitFor() }
                    killer.interrupt()
                    reader.join(1_000)
                }
                is HelperProtocol.Command.Audio -> {
                    // One call at a time: a new session replaces a stale one.
                    capture.getAndSet(sock)?.let { runCatching { it.close() } }
                    val opened = CallCapture.open(cmd.source, cmd.rate) ?: run { reply("ERR no-audio-source"); return }
                    reply("OK ${opened.source}")
                    CallCapture.pump(opened.record, out)
                    capture.compareAndSet(sock, null)
                }
            }
        } catch (_: Exception) {
            // Client went away mid-request.
        } finally {
            runCatching { sock.close() }
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 4_096) {
            val c = input.read()
            if (c < 0) return sb.toString().ifEmpty { null }
            if (c == '\n'.code) return sb.toString()
            sb.append(c.toChar())
        }
        return null
    }
}

/** Request lines understood by [ShellDaemon]. Pure, so it is unit-tested. */
object HelperProtocol {
    sealed interface Command {
        data object Ping : Command
        data object Quit : Command
        data class Audio(val source: Int, val rate: Int) : Command
        data class Shell(val command: String, val timeoutMs: Long = 10_000) : Command
    }

    fun parse(line: String): Command? {
        val t = line.trimEnd('\r')
        return when {
            t == "PING" -> Command.Ping
            t == "QUIT" -> Command.Quit
            t.startsWith("AUDIO ") -> {
                val parts = t.removePrefix("AUDIO ").split(' ')
                val source = parts.getOrNull(0)?.toIntOrNull() ?: return null
                Command.Audio(source, CallCapture.sanitizeRate(parts.getOrNull(1)?.toIntOrNull()))
            }
            t.startsWith("SH ") -> t.removePrefix("SH ").takeIf { it.isNotBlank() }?.let { Command.Shell(it) }
            else -> null
        }
    }

    fun audio(source: Int, rate: Int) = "AUDIO $source $rate"
    fun shell(command: String): String? = command.takeIf { '\n' !in it && it.isNotBlank() }?.let { "SH $it" }
}

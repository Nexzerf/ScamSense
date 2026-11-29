/*
 * Part of ScamSense. The capture approach (shell-uid AudioRecord with vendor workarounds)
 * is adapted from CallVault (https://github.com/madkongo/CallVault), a fork of
 * ShizuCallRecorder (https://github.com/kitsumed/ShizuCallRecorder), Copyright (C) kitsumed (Med).
 * Licensed under the GNU GPL v3 with additional Section 7 terms — see LICENSE and NOTICE.md.
 */
package com.scamsense.app.livecall.shell

import android.media.MediaRecorder
import android.os.Looper
import androidx.annotation.Keep
import java.io.BufferedOutputStream
import java.io.FileDescriptor
import java.io.FileOutputStream
import kotlin.system.exitProcess

/**
 * Entry point of the call-audio helper: a bare `app_process` started through Shizuku as
 * the shell user (`CLASSPATH=<apk> app_process /system/bin <this class> <source> <rate>`).
 *
 * It deliberately does not use Shizuku's "user service" starter: on some ColorOS builds that
 * starter crashes inside LoadedApk.makeApplication before any app code runs.
 *
 * Protocol on stdout: one text line `OK <source>` or `ERR <reason>`, then raw 16-bit
 * little-endian mono PCM until the app closes the pipe (or stdin reaches EOF).
 * Nothing is written to storage.
 */
@Keep
object ShellMain {

    @Keep
    @JvmStatic
    fun main(args: Array<String>) {
        val out = BufferedOutputStream(FileOutputStream(FileDescriptor.out), 8_192)
        fun reply(line: String) { out.write((line + "\n").toByteArray()); out.flush() }

        val source = args.getOrNull(0)?.toIntOrNull() ?: MediaRecorder.AudioSource.VOICE_DOWNLINK
        val rate = CallCapture.sanitizeRate(args.getOrNull(1)?.toIntOrNull())

        // The framework expects a main looper and an ActivityThread with an Application
        // in the process; a bare app_process has neither.
        @Suppress("DEPRECATION") // app_process has no ActivityThread; a main looper is still needed
        runCatching { if (Looper.getMainLooper() == null) Looper.prepareMainLooper() }
        ShellApplication.install()

        val opened = CallCapture.open(source, rate) ?: run {
            reply("ERR no-audio-source")
            exitProcess(2)
        }
        val rec = opened.record
        val used = opened.source
        reply("OK $used")

        // The app ends the session by closing our stdin (or killing the process).
        Thread({
            runCatching { while (System.`in`.read() >= 0) Unit }
            runCatching { rec.stop() }
            exitProcess(0)
        }, "stdin-watch").apply { isDaemon = true; start() }

        CallCapture.pump(rec, out)
        exitProcess(0)
    }
}

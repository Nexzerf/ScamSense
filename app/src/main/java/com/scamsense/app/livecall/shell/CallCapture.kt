/*
 * Part of ScamSense. The capture approach (shell-uid AudioRecord with vendor workarounds)
 * is adapted from CallVault (https://github.com/madkongo/CallVault), a fork of
 * ShizuCallRecorder (https://github.com/kitsumed/ShizuCallRecorder), Copyright (C) kitsumed (Med).
 * Licensed under the GNU GPL v3 with additional Section 7 terms — see LICENSE and NOTICE.md.
 */
package com.scamsense.app.livecall.shell

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import java.io.OutputStream

/** Opens call audio as the shell user and pumps raw PCM to a stream (shared by [ShellMain] and [ShellDaemon]). */
internal object CallCapture {

    class Opened(val record: AudioRecord, val source: Int)

    fun open(source: Int, rate: Int): Opened? {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(rate, channel, encoding).coerceAtLeast(4_096)
        val bufferBytes = maxOf(minBuf, rate) // ≈ 0.5 s
        val candidates = if (source == MediaRecorder.AudioSource.MIC) listOf(source)
        else listOf(source, MediaRecorder.AudioSource.VOICE_CALL).distinct()
        for (s in candidates) {
            val rec = HostAudioRecord.open(s, rate, channel, encoding, bufferBytes) ?: continue
            if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); continue }
            val started = runCatching { HostAudioRecord.start(rec) }.isSuccess &&
                rec.recordingState == AudioRecord.RECORDSTATE_RECORDING
            if (!started) { rec.release(); continue }
            return Opened(rec, s)
        }
        return null
    }

    /** Copies PCM until the reader goes away (write fails) or the recorder stops. */
    fun pump(rec: AudioRecord, out: OutputStream) {
        val buf = ByteArray(3_200) // 100 ms at 16 kHz
        try {
            while (true) {
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) break
                if (n > 0) { out.write(buf, 0, n); out.flush() }
            }
        } catch (_: IOException) {
            // The app closed its end: the call ended or listening stopped.
        } finally {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
    }

    fun sanitizeRate(rate: Int?): Int = rate?.takeIf { it in 8_000..48_000 } ?: 16_000
}

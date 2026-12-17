package com.scamsense.app.ai

import android.content.Context
import com.scamsense.app.livecall.ModelDownloadException
import com.scamsense.core.ai.MessageModel
import com.scamsense.core.ai.OnnxMessageModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext

/**
 * The optional AI checker: a Thai SMS scam classifier (CyberSense, fine-tuned from
 * WangchanBERTa; CC BY-SA 4.0) converted to ONNX with int8 weights, downloaded once (~164 MB)
 * and run on the phone. Messages and calls never leave the phone.
 *
 * Measured on real Thai SMS (docs/evaluation/REAL_SMS.md), keyword rules alone catch about 44%
 * of scam SMS and rules + this model about 69%, with a few more false alarms.
 *
 * Model v2 added a second output for call transcripts (docs/LIVE_CALL.md). v3-mix retrains that
 * output with more real calls and with normal calls that sound like scams, so it raises far fewer
 * false alarms (models/message-ai-v3-mix/README.md). v5 retrains the message output, so it catches more
 * scam SMS (models/message-ai-v5/README.md); v6 adds a call output that catches many more scam
 * calls (models/message-ai-v6/README.md); v7 retrains the message output again with more data
 * (models/message-ai-v7/README.md). A phone that still
 * has an older version keeps using it until the user downloads the update in Settings.
 */
object MessageAi {

    /**
     * One file the app keeps, fetched from [urls] (joined in order) and checked by size and
     * SHA-256 before it is used.
     */
    class Part(val name: String, val urls: List<String>, val bytes: Long, val sha256: String)

    /**
     * models/message-ai-v7 in the OnTumMai repository, pinned to the commit that added it, so
     * the files cannot change under the app. The model is split in four (GitHub's file-size limits).
     */
    private const val BASE =
        "https://raw.githubusercontent.com/nexzerf/scamsense/429e36e0e5948a44adbc7630e874f24ca7d6003c/models/message-ai-v7/"
    val PARTS = listOf(
        Part(MODEL, (0..3).map { BASE + "$MODEL.part$it" }, 156_783_585L, "407f159fffb3f74ad6a4709636c20172313b503e93d63b3407a7384197124178"),
        Part(VOCAB, listOf(BASE + VOCAB), 958_940L, "7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384"),
    )

    /**
     * Older versions, still used where they were downloaded before the current one, newest first:
     * folder, then name and size of each file. v6, v5, v3-mix and v2 check messages and calls; v1 only messages.
     */
    private val LEGACY = listOf(
        "message-ai-v6" to mapOf(MODEL to 163_901_005L, VOCAB to 958_940L),
        "message-ai-v5" to mapOf(MODEL to 163_901_005L, VOCAB to 958_940L),
        "message-ai-v3-mix" to mapOf(MODEL to 163_901_005L, VOCAB to 958_940L),
        "message-ai-v2" to mapOf(MODEL to 163_901_005L, VOCAB to 958_940L),
        "message-ai-v1" to mapOf(MODEL to 106_392_316L, VOCAB to 958_940L),
    )
    const val MODEL = "model.int8.onnx"
    const val VOCAB = "vocab.tsv"
    val TOTAL_MB: Int get() = (PARTS.sumOf { it.bytes } / 1_000_000).toInt()

    /** Attribution the model's CC BY-SA 4.0 licence asks for (shown under Settings → About). */
    const val CREDIT = "AI ตรวจข้อความและบทสนทนา: CyberSense (FRAMERIA/cybersense-wangchanberta) ต่อยอดจาก WangchanBERTa " +
        "ของ VISTEC-depa AI Research Institute of Thailand (CC BY-SA 4.0) แปลงเป็น ONNX int8 " +
        "และเพิ่มส่วนตรวจบทสนทนาโดย OnTumMai ภายใต้สัญญาอนุญาตเดียวกัน"

    /** Needs ONNX Runtime, which comes with the ARM speech engine (not on x86 emulators). */
    val isSupported: Boolean get() = com.scamsense.app.livecall.ZipformerEngine.isAvailable

    private const val DIR = "message-ai-v7"
    private const val READY = "ready"

    private fun dir(context: Context) = File(File(context.noBackupFilesDir, "models"), DIR)
    private fun legacyDirs(context: Context) = LEGACY.map { (name, _) -> File(File(context.noBackupFilesDir, "models"), name) }

    private fun currentInstalled(context: Context): Boolean =
        File(dir(context), READY).isFile && PARTS.all { File(dir(context), it.name).length() == it.bytes }

    /** The newest older version that is downloaded and verified, or null. */
    private fun legacyInstalled(context: Context): File? =
        LEGACY.zip(legacyDirs(context)).firstOrNull { (v, d) -> File(d, READY).isFile && v.second.all { (n, b) -> File(d, n).length() == b } }?.second

    /** Some version is downloaded and verified (the AI can check messages). */
    fun isInstalled(context: Context): Boolean = currentInstalled(context) || legacyInstalled(context) != null

    /** Only an older version is here: it keeps working until the update is downloaded. */
    fun updateAvailable(context: Context): Boolean = !currentInstalled(context) && legacyInstalled(context) != null

    /** What the update brings to this phone, shown above the update button. */
    fun updateNote(context: Context): String =
        when (legacyInstalled(context)?.name) {
            "message-ai-v1" -> "รุ่นใหม่ช่วยฟังบทสนทนาระหว่างโทรด้วย และจับ SMS หลอกลวงได้มากขึ้น"
            "message-ai-v6" -> "รุ่นใหม่จับ SMS หลอกลวงได้มากขึ้น และเตือนผิดกับ OTP และข้อความทั่วไปน้อยลง"
            "message-ai-v5" -> "รุ่นใหม่จับสายมิจฉาชีพระหว่างโทรและ SMS หลอกลวงได้มากขึ้น"
            else -> "รุ่นใหม่จับสายมิจฉาชีพระหว่างโทรและ SMS หลอกลวงได้มากขึ้น"
        }

    fun sizeBytes(context: Context): Long =
        (listOf(dir(context)) + legacyDirs(context)).sumOf { d -> d.listFiles().orEmpty().sumOf { it.length() } }

    /** What the AI checker is doing on this phone, shown in Settings. */
    sealed interface Status {
        data object NotLoaded : Status
        /** Loaded, and the [PROBE] scam message scored [probe] (should be high). */
        data class Ready(val probe: Float, val loadMs: Long) : Status
        /** [reason] is shown to the user; [detail] (the technical error) only goes to the log. */
        data class Failed(val reason: String, val detail: String = "") : Status
    }

    /**
     * A job-scam text from the repository's own benchmark that the keyword rules let through
     * and the model scores 0.999: the self-test, and the example to try by hand.
     */
    const val PROBE = "รับสมัครพนักงานรีวิวโรงแรม ทำผ่านมือถือ ได้เงินทุกวัน โอนค่าสมัครสมาชิก 500 บาทก่อนเริ่มงาน"

    private val _status = kotlinx.coroutines.flow.MutableStateFlow<Status>(Status.NotLoaded)
    val status: kotlinx.coroutines.flow.StateFlow<Status> = _status

    @Volatile private var loaded: MessageModel? = null
    private var session: OnnxMessageModel? = null
    @Volatile private var failed = false
    private val lock = Any()

    /**
     * Left on disk while the model is loading and self-testing. Native code that crashes kills
     * the app without an exception, so a marker still there on the next start means "this
     * crashed the app last time": the model is then not loaded again until the user asks
     * ([retry]), so the app can never get stuck closing itself at every start.
     */
    private const val LOADING = "loading"

    /**
     * The model when it is installed and [enabled], loading it on first use (a second or two;
     * call off the main thread). Null when it is not installed or cannot run on this phone.
     */
    fun current(context: Context, enabled: Boolean): MessageModel? {
        if (!enabled || failed || !isSupported) return null
        loaded?.let { return it }
        if (!isInstalled(context)) return null
        synchronized(lock) {
            loaded?.let { return it }
            if (failed) return null
            val d = if (currentInstalled(context)) dir(context) else legacyInstalled(context) ?: return null
            val marker = File(d, LOADING)
            if (marker.exists()) return fail(PAUSED, "app closed while loading last time")
            marker.writeText("1")
            val t0 = android.os.SystemClock.elapsedRealtime()
            val model = try {
                OnnxMessageModel(File(d, MODEL), File(d, VOCAB), threads = 2)
            } catch (t: Throwable) {
                marker.delete()
                return fail(UNAVAILABLE, "load: $t")
            }
            val probe = try {
                model.score(PROBE)
            } catch (t: Throwable) {
                marker.delete()
                runCatching { model.close() }
                return fail(UNAVAILABLE, "self-test: $t")
            }
            marker.delete()
            val ms = android.os.SystemClock.elapsedRealtime() - t0
            _status.value = Status.Ready(probe, ms)
            log("AI message model ${d.name} ready in ${ms}ms, call head ${model.hasCallHead}, self-test score %.3f".format(probe))
            val checked = object : MessageModel {
                // Each use holds the model's lock, so closing it (delete, update) waits instead of
                // freeing native memory under a running check.
                override fun scamProbability(text: String): Float? =
                    try { synchronized(model) { model.score(text) } } catch (t: Throwable) {
                        log("AI message model error: ${t.javaClass.simpleName}: ${t.message}")
                        null
                    }

                override fun callScamProbability(window: String): Float? =
                    if (!model.hasCallHead) null else try { synchronized(model) { model.callScore(window) } } catch (t: Throwable) {
                        log("AI call model error: ${t.javaClass.simpleName}: ${t.message}")
                        null
                    }
            }
            session = model
            loaded = checked
            return checked
        }
    }

    private const val PAUSED = "ครั้งก่อนเปิดไม่สำเร็จ จึงพักไว้"
    private const val UNAVAILABLE = "ใช้งานไม่ได้บนเครื่องนี้"

    private fun fail(reason: String, detail: String): MessageModel? {
        failed = true
        _status.value = Status.Failed(reason, detail)
        log("AI message model failed: $detail")
        return null
    }

    private fun log(line: String) {
        android.util.Log.w("MessageAi", line)
        runCatching { com.scamsense.app.livecall.adb.AdbLog.add(line) }
    }

    /**
     * The Settings "test" button: scores [PROBE] with the model, loading it first if needed
     * (also after a failure, or after the app closed while loading), and says why not when it
     * cannot run. A model already loaded (the app preloads it at start) is tested in place.
     */
    fun selfTest(context: Context): Status {
        synchronized(lock) {
            session?.let { model ->
                val t0 = android.os.SystemClock.elapsedRealtime()
                try {
                    _status.value = Status.Ready(synchronized(model) { model.score(PROBE) }, android.os.SystemClock.elapsedRealtime() - t0)
                } catch (t: Throwable) {
                    fail(UNAVAILABLE, "self-test: $t")
                }
                return _status.value
            }
            File(dir(context), LOADING).delete()
            legacyDirs(context).forEach { File(it, LOADING).delete() }
            failed = false
            _status.value = Status.NotLoaded
        }
        current(context, enabled = true)
        if (_status.value == Status.NotLoaded) {
            // current() gave up before trying to load: say which check stopped it.
            when {
                !isSupported -> fail("เครื่องนี้ไม่รองรับ", "not supported")
                !isInstalled(context) -> fail("ไฟล์ไม่ครบ ลองลบแล้วดาวน์โหลดใหม่", "not installed")
                else -> fail(UNAVAILABLE, "not loaded")
            }
        }
        return _status.value
    }

    fun delete(context: Context) {
        synchronized(lock) {
            unload()
            failed = false
            _status.value = Status.NotLoaded
        }
        dir(context).deleteRecursively()
        legacyDirs(context).forEach { it.deleteRecursively() }
    }

    /** Call with [lock] held. Waits for a check that is using the model, then frees it. */
    private fun unload() {
        session?.let { m -> synchronized(m) { runCatching { m.close() } } }
        session = null
        loaded = null
    }

    /** Downloads both files to .part, checks size and SHA-256, then marks the folder ready. */
    suspend fun download(context: Context, onProgress: (Float) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        val d = dir(context)
        runCatching {
            d.mkdirs()
            File(d, READY).delete()
            @Suppress("UsableSpace")
            val free = d.usableSpace
            if (free < 300_000_000L) throw ModelDownloadException(
                "พื้นที่ในเครื่องไม่พอ ต้องว่างอย่างน้อย 300 MB (ตอนนี้ว่าง ${free / 1_000_000} MB)")
            val total = PARTS.sumOf { it.bytes }.toFloat()
            var done = 0L
            for (p in PARTS) {
                val target = File(d, p.name)
                if (target.length() == p.bytes && sha256(target) == p.sha256) { done += p.bytes; continue }
                val part = File(d, p.name + ".part")
                part.delete()
                for (url in p.urls) fetch(url, part) { n -> done += n; onProgress((done / total).coerceAtMost(0.99f)) }
                if (part.length() != p.bytes || sha256(part) != p.sha256) {
                    part.delete()
                    throw ModelDownloadException("ไฟล์โมเดลไม่ถูกต้อง ลองดาวน์โหลดใหม่")
                }
                target.delete()
                if (!part.renameTo(target)) throw IOException("could not save model")
            }
            File(d, READY).writeText("1")
            synchronized(lock) {
                // An older version is replaced: unload it (the next check loads this one) and free its space.
                unload()
                failed = false
                _status.value = Status.NotLoaded
                legacyDirs(context).forEach { it.deleteRecursively() }
            }
            onProgress(1f)
        }.onFailure {
            d.listFiles { f -> f.name.endsWith(".part") }?.forEach(File::delete)
        }.recoverCatching { e ->
            throw if (e is ModelDownloadException) e else ModelDownloadException("ดาวน์โหลดไม่สำเร็จ ตรวจสอบอินเทอร์เน็ตแล้วลองใหม่")
        }
    }

    private suspend fun fetch(url: String, dest: File, onBytes: (Long) -> Unit) {
        val c = (URL(url).openConnection() as HttpsURLConnection).apply { connectTimeout = 15_000; readTimeout = 60_000 }
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            c.inputStream.use { input ->
                java.io.FileOutputStream(dest, true).use { out -> // appends: pieces are joined in order
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        onBytes(n.toLong())
                    }
                }
            }
        } finally { c.disconnect() }
    }

    internal fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val buf = ByteArray(1 shl 16)
            while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

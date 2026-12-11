package com.scamsense.app.livecall

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext

/** A download failure with a message meant for the user (Thai). */
class ModelDownloadException(message: String) : IOException(message)

/**
 * The one speech model for live listening: the Thai Zipformer (k2-fsa icefall, trained on
 * GigaSpeech2 Thai), run by sherpa-onnx. Downloaded once (~135 MB, Wi-Fi recommended) into
 * app-private storage. Earlier versions also offered Thonburian Whisper, which decodes in
 * 30-second windows and on phones could warn a minute late; it was removed so there is one
 * model, no choice to get wrong, and a smaller app.
 */
object SpeechModel {

    /** Stored in settings (`liveModel`); older Whisper ids are read as this one. */
    const val ID = "zipformer"
    const val APPROX_DOWNLOAD_MB = 135
    private const val FOLDER = "zipformer-th"
    private const val MIN_ENCODER_BYTES = 150_000_000L

    /** The native library ships for ARM phones only (not x86 emulators). */
    val isAvailable: Boolean get() = ZipformerEngine.isAvailable

    private fun modelsDir(context: Context) = File(context.noBackupFilesDir, "models").apply { mkdirs() }

    fun dir(context: Context) = File(modelsDir(context), FOLDER)

    fun isInstalled(context: Context): Boolean {
        val d = dir(context)
        return ZipformerEngine.FILES.all { File(d, it).isFile } && File(d, ZipformerEngine.ENCODER).length() >= MIN_ENCODER_BYTES
    }

    fun sizeBytes(context: Context): Long = dir(context).listFiles().orEmpty().sumOf { it.length() }

    fun delete(context: Context) {
        dir(context).deleteRecursively()
    }

    /** Loads the recogniser (with the scam hotwords from the APK), or null if it cannot run here. */
    fun load(context: Context): SpeechToText? =
        runCatching { if (isAvailable && isInstalled(context)) ZipformerEngine.load(dir(context), context) else null }.getOrNull()

    /**
     * Files left by older versions: Whisper models (generic and Thonburian) and half-finished
     * conversions. Removed at start-up to give the space back.
     */
    fun removeLegacy(context: Context) {
        val d = modelsDir(context)
        for (name in LEGACY_FILES) File(d, name).deleteRecursively()
    }

    internal val LEGACY_FILES = listOf(
        "ggml-base-q5_1.bin", "ggml-small-q5_1.bin",
        "ggml-thai-q5_1.bin", "ggml-thai-small-q5_1.bin", "ggml-thai-medium-q5_1.bin",
        "hf-work", "convert-f16.part", "convert-q.part", "import.part", "import-q.part",
    )

    /**
     * SHA-256 of each file we keep from the 2024-06-20 release archive. The release is not
     * signed and GitHub can serve whatever the asset is replaced with, so a file that does not
     * match is thrown away rather than loaded into the native recogniser.
     */
    internal val ZIPFORMER_SHA256 = mapOf(
        "encoder-epoch-12-avg-5.int8.onnx" to "9ceb14519103b854bafb41b952ac0aaedc037825c9d5aa991a8849f93d8cfc7d",
        "decoder-epoch-12-avg-5.int8.onnx" to "08c81d3be3d55c5b54094267785ca90ceb397d76c79c68250c63f136a088a187",
        "joiner-epoch-12-avg-5.int8.onnx" to "6ee983924b39ed7d5a57a57963daeaaeafcfc2095f0eae5bb0446fbba34842cf",
        "tokens.txt" to "dd5fc99e7251a7dff28d459d812607c6dd4a3acfd248bdd8d869a5c251fc44f5",
    )

    /**
     * Reads the model archive (.tar.bz2) and writes the int8 encoder/decoder/joiner and
     * tokens.txt into [dir] under the names [ZipformerEngine] expects; returns as soon as it has
     * all four. Throws if the archive ends first, or if a file's SHA-256 differs from [sha256]
     * (null skips the check; tests use small stand-in files).
     */
    internal fun extractZipformer(
        input: java.io.InputStream, dir: File, onProgress: (Float) -> Unit = {},
        sha256: Map<String, String>? = ZIPFORMER_SHA256,
    ) {
        val wanted = mapOf(
            "encoder-epoch-12-avg-5.int8.onnx" to ZipformerEngine.ENCODER,
            "decoder-epoch-12-avg-5.int8.onnx" to ZipformerEngine.DECODER,
            "joiner-epoch-12-avg-5.int8.onnx" to ZipformerEngine.JOINER,
            "tokens.txt" to ZipformerEngine.TOKENS,
        )
        val bz = org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream(java.io.BufferedInputStream(input, 1 shl 16))
        val tar = org.apache.commons.compress.archivers.tar.TarArchiveInputStream(bz)
        var got = 0
        var done = 0L
        val buf = ByteArray(256 * 1024)
        while (got < wanted.size) {
            val e = tar.nextTarEntry ?: break
            val name = e.name.substringAfterLast('/')
            val out = wanted[name]
            if (out == null || e.isDirectory) { done += e.size; continue }
            val md = java.security.MessageDigest.getInstance("SHA-256")
            File(dir, out).outputStream().use { o ->
                while (true) {
                    val n = tar.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    md.update(buf, 0, n)
                    done += n
                    onProgress((done.toFloat() / ZIPFORMER_NEEDED).coerceIn(0f, 0.99f))
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (sha256 != null && sha256[name] != hex) {
                File(dir, out).delete()
                throw ModelDownloadException("ไฟล์โมเดลไม่ตรงกับต้นฉบับ ลองดาวน์โหลดใหม่ภายหลัง")
            }
            got++
        }
        if (got < wanted.size) throw ModelDownloadException("ไฟล์โมเดลไม่ครบ ลองดาวน์โหลดใหม่")
    }

    /** sherpa-onnx's packaging of the k2-fsa Thai Zipformer (GitHub release, tar.bz2). */
    private const val ZIPFORMER_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-zipformer-thai-2024-06-20.tar.bz2"
    /** Archive bytes up to and including tokens.txt (the big fp32 encoder comes after it). */
    private const val ZIPFORMER_NEEDED = 158_000_000L

    /**
     * Streams the archive over HTTPS (system CAs only, per network_security_config), keeps only
     * the int8 encoder/decoder/joiner and tokens.txt, and stops as soon as it has them, so the
     * 590 MB full-precision encoder at the end is never fetched.
     */
    suspend fun download(context: Context, onProgress: (Float) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            val target = dir(context)
            val part = File(modelsDir(context), "zipformer.part").apply { deleteRecursively(); mkdirs() }
            runCatching {
                @Suppress("UsableSpace") // a plain check before a big download
                val free = modelsDir(context).usableSpace
                if (free < 400_000_000L) throw ModelDownloadException(
                    "พื้นที่ในเครื่องไม่พอ ต้องว่างอย่างน้อย 400 MB (ตอนนี้ว่าง ${free / 1_000_000} MB)")
                val ctx = coroutineContext
                val c = (URL(ZIPFORMER_URL).openConnection() as HttpsURLConnection).apply { connectTimeout = 15_000; readTimeout = 60_000 }
                try {
                    if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
                    extractZipformer(c.inputStream, part, onProgress = { ctx.ensureActive(); onProgress(it) })
                } finally {
                    c.disconnect() // stop the transfer: the rest of the archive is not needed
                }
                if (File(part, ZipformerEngine.ENCODER).length() < MIN_ENCODER_BYTES) throw ModelDownloadException("ไฟล์โมเดลเสียหาย ลองดาวน์โหลดใหม่")
                target.deleteRecursively()
                if (!part.renameTo(target)) throw IOException("could not save model")
                onProgress(1f)
                target
            }.onFailure { part.deleteRecursively() }.recoverCatching { e ->
                throw if (e is ModelDownloadException) e else ModelDownloadException("ดาวน์โหลดไม่สำเร็จ ตรวจสอบอินเทอร์เน็ตแล้วลองใหม่")
            }
        }
}

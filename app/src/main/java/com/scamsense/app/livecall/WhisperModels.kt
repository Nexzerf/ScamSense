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

/** Speech models downloaded once (Wi-Fi recommended) into app-private storage. */
/**
 * Speech models for live listening. All three are Thonburian Whisper (Biomedical and Data Lab,
 * Mahidol University), trained for Thai, in sizes for different phones. Each is downloaded as
 * a Hugging Face checkpoint and converted + shrunk (q5_1) on the phone, because no
 * phone-sized whisper.cpp build of them is published.
 */
enum class WhisperModel(
    val id: String,
    /** Short chip label. */
    val short: String,
    val label: String,
    val fileName: String,
    val minBytes: Long,
    /** Size on the phone after shrinking, MB (approximate). */
    val approxMb: Int,
    /** RAM this model is meant for, GB. */
    val minRamGb: Int,
    val hfRepo: String,
    val engine: Engine = Engine.WHISPER,
) {
    /** Fastest: a model built for speech recognition, not Whisper. ARM phones only. */
    TURBO(
        "zipformer", "เร็วมาก", "Thai Zipformer (k2-fsa, เทรนด้วยเสียงไทยหลายพันชั่วโมง) แปลงไวกว่า Whisper หลายเท่า เหมาะกับทุกเครื่อง · ในเครื่อง ~160 MB · ดาวน์โหลดครั้งเดียว ~135 MB",
        "zipformer-th", 150_000_000, 160, 3, "", Engine.ZIPFORMER,
    ),
    FAST(
        "thai", "เร็ว", "Thonburian ขนาดเล็กแบบกลั่น (distill-small) ตอบไวที่สุด เหมาะกับเครื่อง RAM 3–4 GB · ในเครื่อง ~130 MB · ดาวน์โหลดครั้งเดียว ~0.5–1 GB",
        "ggml-thai-q5_1.bin", 20_000_000, 130, 3, "biodatlab/distill-whisper-th-small",
    ),
    BALANCED(
        "thai_small", "สมดุล", "Thonburian small เต็มรูปแบบ แม่นขึ้น ช้ากว่าเล็กน้อย เหมาะกับเครื่อง RAM 4–6 GB · ในเครื่อง ~180 MB · ดาวน์โหลดครั้งเดียว ~1 GB",
        "ggml-thai-small-q5_1.bin", 60_000_000, 180, 4, "biodatlab/whisper-th-small-combined",
    ),
    ACCURATE(
        "thai_medium", "แม่นยำ", "Thonburian medium แบบกลั่น แม่นที่สุด แต่หนัก ต้องเครื่องแรง RAM 8 GB ขึ้นไป · ในเครื่อง ~300 MB · ดาวน์โหลดครั้งเดียว ~1.5–3 GB",
        "ggml-thai-medium-q5_1.bin", 100_000_000, 300, 8, "biodatlab/distill-whisper-th-medium",
    ),
    ;

    enum class Engine { WHISPER, ZIPFORMER }

    companion object {
        /**
         * Older ids ("base", "small": generic Whisper) fall back to the fast Thai model, and so
         * does Zipformer on a phone that cannot run it (not ARM).
         */
        fun byId(id: String) = entries.firstOrNull { it.id == id }
            ?.takeIf { it.engine != Engine.ZIPFORMER || ZipformerEngine.isAvailable } ?: FAST

        /** Thai Zipformer where it runs (fast and accurate on every phone), else by RAM. */
        fun recommended(context: Context): WhisperModel {
            if (ZipformerEngine.isAvailable) return TURBO
            val mi = android.app.ActivityManager.MemoryInfo()
            context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(mi)
            val gb = mi.totalMem / 1_000_000_000.0
            return when { gb >= 7.0 -> ACCURATE; gb >= 4.5 -> BALANCED; else -> FAST }
        }

        fun ramGb(context: Context): Int {
            val mi = android.app.ActivityManager.MemoryInfo()
            context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(mi)
            return Math.round(mi.totalMem / 1_000_000_000.0).toInt()
        }
    }
}

/** A download failure with a message meant for the user (Thai). */
class ModelDownloadException(message: String) : IOException(message)

object WhisperModels {

    private fun dir(context: Context) = File(context.noBackupFilesDir, "models").apply { mkdirs() }

    fun file(context: Context, model: WhisperModel) = File(dir(context), model.fileName)

    fun isInstalled(context: Context, model: WhisperModel): Boolean {
        val f = file(context, model)
        if (model.engine == WhisperModel.Engine.ZIPFORMER) {
            return ZipformerEngine.FILES.all { File(f, it).isFile } && File(f, ZipformerEngine.ENCODER).length() >= model.minBytes
        }
        return f.length() >= model.minBytes && hasGgmlMagic(f)
    }

    /** Bytes on disk (a file, or the Zipformer's folder). */
    fun sizeBytes(context: Context, model: WhisperModel): Long =
        file(context, model).let { f -> if (f.isDirectory) f.listFiles().orEmpty().sumOf { it.length() } else f.length() }

    /** The quickest model that runs on this phone. */
    fun fastest(): WhisperModel = if (ZipformerEngine.isAvailable) WhisperModel.TURBO else WhisperModel.FAST

    fun delete(context: Context, model: WhisperModel) {
        file(context, model).deleteRecursively()
    }

    /**
     * Downloads over HTTPS (system CAs only, per network_security_config) to a .part file,
     * checks size and the ggml magic header, then atomically renames.
     */
    suspend fun download(context: Context, model: WhisperModel, onProgress: (Float) -> Unit): Result<File> =
        if (model.engine == WhisperModel.Engine.ZIPFORMER) downloadZipformer(context, model, onProgress)
        else downloadAndConvert(context, model, model.hfRepo, onProgress)

    /**
     * Reads the model archive (.tar.bz2) and writes the int8 encoder/decoder/joiner and
     * tokens.txt into [dir] under the names [ZipformerEngine] expects; returns as soon as it has
     * all four. Throws if the archive ends first.
     */
    internal fun extractZipformer(input: java.io.InputStream, dir: File, onProgress: (Float) -> Unit = {}) {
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
            val out = wanted[e.name.substringAfterLast('/')]
            if (out == null || e.isDirectory) { done += e.size; continue }
            File(dir, out).outputStream().use { o ->
                while (true) {
                    val n = tar.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    done += n
                    onProgress((done.toFloat() / ZIPFORMER_NEEDED).coerceIn(0f, 0.99f))
                }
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
     * Streams the archive, keeps only the int8 encoder/decoder/joiner and tokens.txt, and stops
     * as soon as it has them, so the 590 MB full-precision encoder at the end is never fetched.
     */
    private suspend fun downloadZipformer(context: Context, model: WhisperModel, onProgress: (Float) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            val target = file(context, model)
            val part = File(dir(context), "zipformer.part").apply { deleteRecursively(); mkdirs() }
            runCatching {
                @Suppress("UsableSpace") // a plain check before a big download; same as the Whisper path
                val free = dir(context).usableSpace
                if (free < 400_000_000L) throw ModelDownloadException(
                    "พื้นที่ในเครื่องไม่พอ ต้องว่างอย่างน้อย 400 MB (ตอนนี้ว่าง ${free / 1_000_000} MB)")
                val ctx = coroutineContext
                val c = open(ZIPFORMER_URL).apply { readTimeout = 60_000 }
                try {
                    if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
                    extractZipformer(c.inputStream, part) { ctx.ensureActive(); onProgress(it) }
                } finally {
                    c.disconnect() // stop the transfer: the rest of the archive is not needed
                }
                if (File(part, ZipformerEngine.ENCODER).length() < model.minBytes) throw ModelDownloadException("ไฟล์โมเดลเสียหาย ลองดาวน์โหลดใหม่")
                target.deleteRecursively()
                if (!part.renameTo(target)) throw IOException("could not save model")
                onProgress(1f)
                target
            }.onFailure { part.deleteRecursively() }.recoverCatching { e ->
                throw if (e is ModelDownloadException) e else ModelDownloadException("ดาวน์โหลดไม่สำเร็จ ตรวจสอบอินเทอร์เน็ตแล้วลองใหม่")
            }
        }


    /** Generic Whisper models offered by older versions; no longer used, removed to free space. */
    fun removeLegacy(context: Context) {
        for (name in listOf("ggml-base-q5_1.bin", "ggml-small-q5_1.bin")) File(dir(context), name).delete()
    }

    /**
     * Downloads a Hugging Face Whisper checkpoint (config.json, vocab.json, safetensors or
     * PyTorch .bin weights),
     * converts it to whisper.cpp format on the phone ([HfWhisperToGgml]) and shrinks it to
     * q5_1. Progress: download 0–75 %, convert 75–92 %, shrink 95 %.
     */
    private suspend fun downloadAndConvert(context: Context, model: WhisperModel, repo: String, onProgress: (Float) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            val work = File(dir(context), "hf-work").apply { deleteRecursively(); mkdirs() }
            val f16 = File(dir(context), "convert-f16.part")
            val quant = File(dir(context), "convert-q.part")
            val target = file(context, model)
            runCatching {
                val base = "https://huggingface.co/$repo/resolve/main/"
                val config = File(work, "config.json").also { fetch(base + "config.json", it) }
                val vocab = File(work, "vocab.json")
                if (!fetchOrMissing(base + "vocab.json", vocab)) fetch("https://huggingface.co/openai/whisper-small/resolve/main/vocab.json", vocab)

                // Single file, or shards listed in model.safetensors.index.json.
                val names = run {
                    val index = File(work, "index.json")
                    if (fetchOrMissing(base + "model.safetensors.index.json", index)) {
                        org.json.JSONObject(index.readText()).getJSONObject("weight_map").let { m ->
                            m.keys().asSequence().map { m.getString(it) }.toSortedSet().toList()
                        }
                    } else if (headStatus(base + "model.safetensors") != 404) {
                        listOf("model.safetensors")
                    } else {
                        // Older uploads only have PyTorch weights: single file or shards.
                        val ptIndex = File(work, "pt-index.json")
                        when {
                            fetchOrMissing(base + "pytorch_model.bin.index.json", ptIndex) ->
                                org.json.JSONObject(ptIndex.readText()).getJSONObject("weight_map").let { m ->
                                    m.keys().asSequence().map { m.getString(it) }.toSortedSet().toList()
                                }
                            headStatus(base + "pytorch_model.bin") != 404 -> listOf("pytorch_model.bin")
                            else -> throw ModelDownloadException("รุ่น \"${model.short}\" ไม่มีไฟล์โมเดลที่แปลงได้ ลองเลือกรุ่นอื่น")
                        }
                    }
                }
                val sizes = names.map { contentLength(base + it) }
                val total = sizes.sum().coerceAtLeast(1)
                val free = android.os.StatFs(dir(context).path).availableBytes
                if (free < total * 16 / 10) throw ModelDownloadException(
                    "พื้นที่ในเครื่องไม่พอ ต้องว่างประมาณ ${total * 16 / 10 / 1_000_000} MB ระหว่างแปลงโมเดล")
                var done = 0L
                val shards = names.map { name ->
                    File(work, name).also { f ->
                        fetch(base + name, f) { n -> done += n; onProgress((0.75f * done / total).coerceAtMost(0.75f)) }
                    }
                }
                coroutineContext.ensureActive()
                val job = coroutineContext[kotlinx.coroutines.Job]
                com.scamsense.core.asr.HfWhisperToGgml.convert(config, vocab, shards, f16,
                    onProgress = { p -> onProgress(0.75f + 0.17f * p.done / p.total.coerceAtLeast(1)) },
                    isCancelled = { job?.isActive == false })
                work.deleteRecursively() // free space before shrinking
                onProgress(0.95f)
                if (!WhisperNative.quantize(f16.path, quant.path) || !hasGgmlMagic(quant)) throw IOException("quantize failed")
                if (!quant.renameTo(target)) throw IOException("could not save model")
                onProgress(1f)
                target
            }.also { work.deleteRecursively(); f16.delete(); quant.delete() }
        }

    private fun open(url: String): HttpsURLConnection =
        (URL(url).openConnection() as HttpsURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }

    private fun contentLength(url: String): Long {
        val c = open(url).apply { requestMethod = "HEAD" }
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} for $url")
            // getContentLengthLong() needs API 24; read the header directly.
            return (c.getHeaderField("Content-Length") ?: c.getHeaderField("X-Linked-Size"))?.toLongOrNull()?.coerceAtLeast(0) ?: 0
        } finally { c.disconnect() }
    }

    private fun headStatus(url: String): Int {
        val c = open(url).apply { requestMethod = "HEAD" }
        return try { c.responseCode } finally { c.disconnect() }
    }

    /** @return false when the file does not exist on the server (404). */
    private suspend fun fetchOrMissing(url: String, dest: File): Boolean {
        val c = open(url).apply { requestMethod = "HEAD" }
        val code = try { c.responseCode } finally { c.disconnect() }
        if (code == 404) return false
        fetch(url, dest)
        return true
    }

    private suspend fun fetch(url: String, dest: File, onBytes: (Long) -> Unit = {}) {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} for $url")
            c.inputStream.use { input ->
                dest.outputStream().use { out ->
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

    /**
     * Imports a whisper.cpp model chosen by the user (e.g. Thonburian Whisper converted on a
     * PC with tools/convert_thonburian.py). f16/f32 files are shrunk to q5_1 on the phone.
     */
    suspend fun importModel(context: Context, model: WhisperModel, uri: android.net.Uri, onPhase: (String) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            if (model.engine != WhisperModel.Engine.WHISPER) {
                return@withContext Result.failure(ModelDownloadException("รุ่นนี้นำเข้าจากไฟล์ไม่ได้ ใช้ปุ่มดาวน์โหลดแทน"))
            }
            val target = file(context, model)
            val raw = File(dir(context), "import.part")
            val quant = File(dir(context), "import-q.part")
            runCatching {
                onPhase("กำลังคัดลอกไฟล์…")
                val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("cannot open file")
                stream.use { input ->
                    raw.outputStream().use { out ->
                        val buf = ByteArray(256 * 1024)
                        var total = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_IMPORT_BYTES) throw IOException("file too large")
                            out.write(buf, 0, n)
                        }
                    }
                }
                if (raw.length() < model.minBytes || !hasGgmlMagic(raw)) throw IOException("not a whisper.cpp model")
                val ftype = headerFtype(raw)
                if (ftype == 0 || ftype == 1) {
                    onPhase("กำลังย่อโมเดลให้เร็วขึ้น อาจใช้เวลาหลายนาที…")
                    if (!WhisperNative.quantize(raw.path, quant.path) || !hasGgmlMagic(quant)) throw IOException("quantize failed")
                    raw.delete()
                    if (!quant.renameTo(target)) throw IOException("could not save model")
                } else {
                    if (!raw.renameTo(target)) throw IOException("could not save model")
                }
                target
            }.also { raw.delete(); quant.delete() }
        }

    /** The 11th header int: 0 = f32, 1 = f16, otherwise already quantized. */
    private fun headerFtype(f: File): Int = runCatching {
        f.inputStream().use { s ->
            val b = ByteArray(48)
            if (s.read(b) != 48) return -1
            java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(44)
        }
    }.getOrDefault(-1)

    private const val MAX_IMPORT_BYTES = 2_000_000_000L

    /** whisper.cpp model files start with the uint32 magic 0x67676d6c ("lmgg" on disk). */
    private fun hasGgmlMagic(f: File): Boolean = runCatching {
        f.inputStream().use { s ->
            val b = ByteArray(4)
            s.read(b) == 4 && b[0] == 0x6c.toByte() && b[1] == 0x6d.toByte() && b[2] == 0x67.toByte() && b[3] == 0x67.toByte()
        }
    }.getOrDefault(false)
}

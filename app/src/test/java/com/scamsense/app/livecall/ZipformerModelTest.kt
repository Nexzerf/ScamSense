package com.scamsense.app.livecall

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files

class ZipformerModelTest {

    private val root = "sherpa-onnx-zipformer-thai-2024-06-20/"

    /** A tar.bz2 laid out like the real release (int8 files, test wavs, tokens.txt, then the big fp32 encoder). */
    private fun archive(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        TarArchiveOutputStream(BZip2CompressorOutputStream(bytes)).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            for ((name, data) in entries) {
                tar.putArchiveEntry(TarArchiveEntry(root + name).apply { size = data.size.toLong() })
                tar.write(data); tar.closeArchiveEntry()
            }
        }
        return bytes.toByteArray()
    }

    /** Fails the test if anything past tokens.txt (the 590 MB encoder) is read. */
    private class Guard(private val inner: InputStream, private val limit: Int) : InputStream() {
        var read = 0
        override fun read(): Int = inner.read().also { if (it >= 0) read++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) read += it }
    }

    @Test fun keepsOnlyTheInt8FilesAndStopsBeforeTheBigEncoder() {
        val big = ByteArray(3_000_000).also { java.util.Random(1).nextBytes(it) } // stands in for the fp32 encoder (incompressible)
        val data = archive(
            "encoder-epoch-12-avg-5.int8.onnx" to "ENC".toByteArray(),
            "decoder-epoch-12-avg-5.onnx" to "fp32-dec".toByteArray(),
            "joiner-epoch-12-avg-5.onnx" to "fp32-join".toByteArray(),
            "joiner-epoch-12-avg-5.int8.onnx" to "JOIN".toByteArray(),
            "decoder-epoch-12-avg-5.int8.onnx" to "DEC".toByteArray(),
            "test_wavs/0.wav" to ByteArray(100),
            "tokens.txt" to "<blk> 0\n".toByteArray(),
            "encoder-epoch-12-avg-5.onnx" to big,
        )
        val dir = Files.createTempDirectory("zipf").toFile()
        val input = Guard(ByteArrayInputStream(data), data.size)
        SpeechModel.extractZipformer(input, dir)
        assertEquals("ENC", File(dir, ZipformerEngine.ENCODER).readText())
        assertEquals("DEC", File(dir, ZipformerEngine.DECODER).readText())
        assertEquals("JOIN", File(dir, ZipformerEngine.JOINER).readText())
        assertEquals("<blk> 0\n", File(dir, ZipformerEngine.TOKENS).readText())
        assertEquals(ZipformerEngine.FILES.toSet(), dir.list()!!.toSet())
        assertTrue("read ${input.read} of ${data.size} bytes", input.read < data.size)
    }

    @Test fun anArchiveWithoutTheTokensIsRejected() {
        val data = archive("encoder-epoch-12-avg-5.int8.onnx" to "ENC".toByteArray())
        val dir = Files.createTempDirectory("zipf").toFile()
        try {
            SpeechModel.extractZipformer(ByteArrayInputStream(data), dir)
            fail("expected a download error")
        } catch (e: ModelDownloadException) {
            assertFalse(File(dir, ZipformerEngine.TOKENS).exists())
        }
    }

    @Test fun theZipformerIsTheOnlyModel() {
        assertEquals("zipformer", com.scamsense.app.data.AppSettings().liveModel)
        assertEquals(SpeechModel.ID, com.scamsense.app.data.AppSettings().liveModel)
    }

    @Test fun whisperFilesFromOlderVersionsAreListedForRemoval() {
        for (f in listOf("ggml-thai-q5_1.bin", "ggml-thai-small-q5_1.bin", "ggml-thai-medium-q5_1.bin", "hf-work"))
            assertTrue(f, f in SpeechModel.LEGACY_FILES)
        assertFalse(SpeechModel.LEGACY_FILES.any { it.startsWith("zipformer") })
    }

    private val assets = File("src/main/assets/zipformer")

    /**
     * sherpa-onnx encodes each hotword with the model's own pieces (bpe.vocab) and gives no error
     * for text it cannot encode, so check here: every phrase must be spelt with the vocab's
     * characters (the vocab writes "ำ" as "ํ" + "า"; a "ำ" in the file would never match) and
     * split fully into vocab pieces, and every line must carry a boost score sherpa can read.
     */
    @Test fun everyHotwordSplitsIntoModelPiecesAndHasAScore() {
        val pieces = File(assets, "bpe.vocab").readLines().map { it.substringBefore('\t') }.filter { it.isNotEmpty() }.toSet()
        val maxLen = pieces.maxOf { it.length }
        fun splits(w: String): Boolean {
            val ok = BooleanArray(w.length + 1).also { it[0] = true }
            for (i in 0 until w.length) if (ok[i]) for (j in i + 1..minOf(w.length, i + maxLen)) if (w.substring(i, j) in pieces) ok[j] = true
            return ok[w.length]
        }
        val lines = File(assets, "hotwords.txt").readLines().filter { it.isNotBlank() }
        assertTrue(lines.size >= 90)
        val seen = HashSet<String>()
        for (line in lines) {
            val m = Regex("""^(\S+) :(\d+(\.\d+)?)$""").matchEntire(line)
            assertTrue("bad line: $line", m != null)
            val (phrase, score) = m!!.destructured
            assertFalse("sara am must be written as nikhahit + aa: $phrase", '\u0E33' in phrase)
            assertTrue("does not split into model pieces: $phrase", splits("\u2581$phrase"))
            assertTrue("score out of range: $line", score.toFloat() in 1.0f..4.0f)
            assertTrue("duplicate: $phrase", seen.add(phrase))
        }
        // The phrases a scammer uses and an ordinary caller does not are boosted most.
        val score = lines.associate { it.substringBefore(" :") to it.substringAfter(" :").toFloat() }
        for (w in listOf("อายัดบัญชี", "บัญชีม้า", "บัญชีปลอดภัย", "รหัสโอทีพี", "ห้ามวางสาย")) assertEquals(w, 3.0f, score.getValue(w), 0f)
        for (w in listOf("โอนเงิน", "คอลเซ็นเตอร์")) assertEquals(w, 2.5f, score.getValue(w), 0f)
    }
}

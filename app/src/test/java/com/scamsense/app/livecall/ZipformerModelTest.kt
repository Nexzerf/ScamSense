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
        WhisperModels.extractZipformer(input, dir)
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
            WhisperModels.extractZipformer(ByteArrayInputStream(data), dir)
            fail("expected a download error")
        } catch (e: ModelDownloadException) {
            assertFalse(File(dir, ZipformerEngine.TOKENS).exists())
        }
    }

    @Test fun zipformerIsListedFirstAndOnlyRunsWithItsEngine() {
        assertEquals(WhisperModel.TURBO, WhisperModel.entries.first())
        // The default for new installs; a phone that cannot run it (here: the JVM) gets Whisper.
        assertEquals("zipformer", com.scamsense.app.data.AppSettings().liveModel)
        assertEquals(if (ZipformerEngine.isAvailable) WhisperModel.TURBO else WhisperModel.FAST, WhisperModel.byId("zipformer"))
        assertEquals(WhisperModel.FAST, WhisperModel.byId("thai"))
    }
}

package com.scamsense.checkapi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant

/** Fixtures below are made up for the tests; no real list is downloaded or used. */
class FeedStoreTest {
    @Test fun normalisationKeepsPathAndQueryAsWritten() {
        assertEquals("https://example.org/", FeedStore.normalize("HTTPS://Example.ORG"))
        assertEquals("https://example.org/a%2Fb?x=1", FeedStore.normalize("https://example.org:443/a%2Fb?x=1#frag"))
        assertEquals("http://example.org:8080/", FeedStore.normalize("http://example.org:8080"))
    }

    @Test fun missingStaleAndFresh() {
        val dir = Files.createTempDirectory("feeds").toFile()
        var now = Instant.now()
        val store = FeedStore(dir) { now }
        store.reload()
        assertEquals("unavailable", store.coverage())
        File(dir, "phishtank.csv").writeText("phish_id,url\n1,https://phish.example/a\n")
        store.reload()
        // Only the lists that are present count (an operator enables the ones it may use); this one is fresh.
        assertEquals("completed", store.coverage())
        now = now.plus(Duration.ofDays(3))
        assertEquals("stale", store.coverage())
        assertEquals("stale", store.status().first { it.name == "phishtank" }.state)
    }

    @Test fun aBadSnapshotNeverReplacesTheLastGoodOne() {
        val dir = Files.createTempDirectory("feeds").toFile()
        val store = FeedStore(dir)
        assertTrue(store.install("phishtank", "phish_id,url\n1,https://phish.example/a\n".toByteArray()))
        assertFalse(store.install("phishtank", "<html>not a list</html>".toByteArray()))
        assertFalse(store.install("phishtank", ByteArray(0)))
        assertFalse(store.install("unknown-list", "https://x.example/\n".toByteArray()))
        assertEquals(1, store.match("https://phish.example/a").size)
        assertFalse(File(dir, "phishtank.csv.tmp").exists())
    }

    @Test fun csvWithQuotes() {
        assertEquals(listOf("1", "a,b", "c\"d"), FeedStore.csvFields("1,\"a,b\",\"c\"\"d\""))
    }
}

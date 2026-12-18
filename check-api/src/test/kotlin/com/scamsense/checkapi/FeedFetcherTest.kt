package com.scamsense.checkapi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.URI
import java.nio.file.Files

/** No network: the download is replaced by made-up answers. */
class FeedFetcherTest {
    private val csv = """
        ################################################################
        # abuse.ch URLhaus Database Dump (CSV - recent URLs)            #
        ################################################################
        # id,dateadded,url,url_status,last_online,threat,tags,urlhaus_link,reporter
        "1","2026-12-18 00:00:00","http://bad.example/x.exe","online","2026-12-18 00:00:00","malware_download","exe","https://urlhaus.abuse.ch/url/1/","test"
    """.trimIndent().toByteArray()

    @Test fun installsTheListAndNeverLogsTheKey() {
        val store = FeedStore(Files.createTempDirectory("feeds").toFile())
        val logs = ArrayList<String>(); var asked: URI? = null
        val f = FeedFetcher(store, "SECRET-KEY", get = { u, f -> asked = u; f.writeBytes(csv); 200 }, log = { logs += it })
        assertTrue(f.fetchUrlhaus())
        assertEquals("https://urlhaus-api.abuse.ch/v2/files/exports/SECRET-KEY/recent.csv", asked.toString())
        assertEquals(1, store.match("http://bad.example/x.exe").size)
        assertEquals("completed", store.coverage())
        assertFalse(logs.any { "SECRET-KEY" in it })
    }

    @Test fun badAnswersKeepTheLastGoodList() {
        val store = FeedStore(Files.createTempDirectory("feeds").toFile())
        val logs = ArrayList<String>()
        var answer: (java.io.File) -> Int = { it.writeBytes(csv); 200 }
        val f = FeedFetcher(store, "SECRET-KEY", get = { _, f -> answer(f) }, log = { logs += it })
        assertTrue(f.fetchUrlhaus())
        answer = { it.writeText("unauthorized"); 401 }
        assertFalse(f.fetchUrlhaus()); assertEquals("http_401", f.lastResult)
        answer = { it.writeText("<html>not a list</html>"); 200 }
        assertFalse(f.fetchUrlhaus()); assertEquals("rejected", f.lastResult)
        answer = { _ -> throw IOException("https://urlhaus-api.abuse.ch/v2/files/exports/SECRET-KEY/recent.csv") }
        assertFalse(f.fetchUrlhaus()); assertEquals("error_IOException", f.lastResult)
        assertEquals(1, store.match("http://bad.example/x.exe").size)
        assertFalse(logs.any { "SECRET-KEY" in it })
        assertFalse(store.tempFileFor("urlhaus")!!.exists())
    }
}

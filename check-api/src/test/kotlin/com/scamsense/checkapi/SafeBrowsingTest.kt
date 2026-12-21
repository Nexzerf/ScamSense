package com.scamsense.checkapi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64

class SafeBrowsingTest {

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)

    @Test fun expressionsFollowTheProtocolExamples() {
        assertEquals(
            setOf("a.b.c/1/2.html?param=1", "a.b.c/1/2.html", "a.b.c/", "a.b.c/1/",
                "b.c/1/2.html?param=1", "b.c/1/2.html", "b.c/", "b.c/1/"),
            SafeBrowsing.expressions("a.b.c", "/1/2.html?param=1").toSet(),
        )
        assertEquals(
            setOf("a.b.c.d.e.f.g/1.html", "a.b.c.d.e.f.g/", "c.d.e.f.g/1.html", "c.d.e.f.g/",
                "d.e.f.g/1.html", "d.e.f.g/", "e.f.g/1.html", "e.f.g/", "f.g/1.html", "f.g/"),
            SafeBrowsing.expressions("a.b.c.d.e.f.g", "/1.html").toSet(),
        )
        assertEquals(setOf("1.2.3.4/1/", "1.2.3.4/"), SafeBrowsing.expressions("1.2.3.4", "/1/").toSet())
        // Fragment dropped, dot segments resolved, host lower-cased.
        assertEquals(setOf("example.com/a/c", "example.com/", "example.com/a/"), SafeBrowsing.expressions("EXAMPLE.com.", "/a/./b/../c#frag").toSet())
        assertEquals(setOf("example.com/"), SafeBrowsing.expressions("example.com", "").toSet())
    }

    @Test fun onlyHashPrefixesAreSentAndTheMatchIsMadeHere() {
        val bad = hash("evil.example/login")
        val sent = ArrayList<URI>()
        val sb = SafeBrowsing("k", { u ->
            sent += u
            200 to """{"fullHashes":[{"fullHash":"${b64(bad)}","fullHashDetails":[{"threatType":"SOCIAL_ENGINEERING"}]},
                {"fullHash":"${b64(hash("other.example/"))}","fullHashDetails":[{"threatType":"MALWARE"}]}],"cacheDuration":"300s"}""".toByteArray()
        })
        val r = sb.check("evil.example", "/login?user=somchai")
        assertEquals(SafeBrowsing.Result.Checked(setOf(SafeBrowsing.Threat.SOCIAL_ENGINEERING)), r)
        val q = sent.single().rawQuery
        assertTrue("alt=json" in q)
        assertFalse("evil" in q); assertFalse("somchai" in q)
        val prefixes = q.split('&').filter { it.startsWith("hashPrefixes=") }.map { Base64.getDecoder().decode(URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8)) }
        assertTrue(prefixes.all { it.size == 4 })
        // Cached: a second look sends nothing.
        sb.check("evil.example", "/login")
        assertEquals(1, sent.size)
        // A full hash that only shares a prefix is not a match.
        assertEquals(SafeBrowsing.Result.Checked(emptySet()), SafeBrowsing("k", { 200 to "{}".toByteArray() }).check("fine.example", "/"))
    }

    @Test fun anErrorIsUnavailableNotClean() {
        val sb = SafeBrowsing("k", { 403 to """{"error":{"status":"PERMISSION_DENIED","message":"API key not valid"}}""".toByteArray() })
        assertTrue(sb.check("x.example", "/") is SafeBrowsing.Result.Unavailable)
    }

    @Test fun aListedLinkIsDangerous() {
        val sb = SafeBrowsing("k", { u ->
            val all = SafeBrowsing.expressions("evil.example", "/pay").map { b64(hash(it)) }
            200 to """{"fullHashes":[{"fullHash":"${all.first()}","fullHashDetails":[{"threatType":"MALWARE"}]}]}""".toByteArray()
        })
        val svc = UrlRiskService(FeedStore(null).also { it.reload() }, safeBrowsing = sb)
        val r = svc.check((UrlInput.parse("https://evil.example/pay") as LinkInput.Ok).link)
        assertEquals("dangerous", r.verdict)
        assertTrue(r.evidence.any { it.code == "feed_malware" })
        assertEquals("completed", r.checks["feeds"])
    }
}

package com.scamsense.checkapi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.time.Duration
import java.time.Instant

/** No network: Cloudflare's answers are made up in the shape of its API reference (read 2026-12-18). */
class UrlScannerTest {
    private val id = "095be615-a8ad-4c33-8e9c-c7612fbf6c9f"
    private class Fake : UrlScanner.Http {
        val calls = ArrayList<Triple<String, URI, String?>>()
        var answers: (String, URI) -> Pair<Int, ByteArray> = { _, _ -> 500 to ByteArray(0) }
        override fun send(method: String, uri: URI, token: String, json: String?): Pair<Int, ByteArray> {
            calls += Triple(method, uri, json); return answers(method, uri)
        }
    }
    private fun link(s: String) = (UrlInput.parse(s) as LinkInput.Ok).link

    @Test fun theQueryStringIsCutBeforeAPublicScan() {
        assertEquals("https://bad.example/login", UrlScanner.shareableUrl(link("https://Bad.example/login?user=0812345678&t=secret#x")))
        assertEquals("http://bad.example:8080/", UrlScanner.shareableUrl(link("http://bad.example:8080?a=1")))
        val f = Fake().apply { answers = { _, _ -> 200 to """{"uuid":"$id","visibility":"public"}""".toByteArray() } }
        val r = UrlScanner("acc", "tok", f).submit(link("https://bad.example/login?user=0812345678"))
        assertEquals(UrlScanner.Submit.Ok(id, "https://bad.example/login"), r)
        val body = f.calls.single().third!!
        assertFalse("0812345678" in body); assertTrue("\"Public\"" in body); assertTrue("mobile" in body)
        assertEquals("https://api.cloudflare.com/client/v4/accounts/acc/urlscanner/v2/scan", f.calls.single().second.toString())
    }

    @Test fun thePageIsOpenedAsAThaiAndroidPhoneInTheChosenChatApp() {
        fun body(from: UrlScanner.OpenedFrom?): kotlinx.serialization.json.JsonObject {
            val f = Fake().apply { answers = { _, _ -> 200 to """{"uuid":"$id"}""".toByteArray() } }
            val s = UrlScanner("acc", "tok", f)
            if (from == null) s.submit(link("https://x.example/")) else s.submit(link("https://x.example/"), from)
            return Json.parseToJsonElement(f.calls.single().third!!).jsonObject
        }
        val line = body(null)
        assertTrue("Android" in line["customagent"]!!.jsonPrimitive.content && "Line/" in line["customagent"]!!.jsonPrimitive.content)
        assertEquals("th-TH,th;q=0.9,en;q=0.5", line["customHeaders"]!!.jsonObject["Accept-Language"]!!.jsonPrimitive.content)
        assertNull(line["referer"])
        val m = body(UrlScanner.OpenedFrom.MESSENGER)
        assertTrue("FB_IAB/Orca-Android" in m["customagent"]!!.jsonPrimitive.content)
        assertEquals("https://l.facebook.com/", m["referer"]!!.jsonPrimitive.content)
        assertTrue("Telegram-Android" in body(UrlScanner.OpenedFrom.TELEGRAM)["customagent"]!!.jsonPrimitive.content)
        assertFalse("; wv)" in body(UrlScanner.OpenedFrom.ANDROID)["customagent"]!!.jsonPrimitive.content)
        assertEquals(UrlScanner.OpenedFrom.TELEGRAM, UrlScanner.OpenedFrom.of(" Telegram "))
        assertEquals(UrlScanner.OpenedFrom.LINE, UrlScanner.OpenedFrom.of("whatever"))
    }

    @Test fun keepsToTheFreePlanLimits() {
        var now = Instant.parse("2026-12-18T00:00:00Z")
        val f = Fake().apply { answers = { _, _ -> 200 to """{"uuid":"$id"}""".toByteArray() } }
        val s = UrlScanner("acc", "tok", f) { now }
        assertTrue(s.submit(link("https://a.example/")) is UrlScanner.Submit.Ok)
        val busy = s.submit(link("https://b.example/")) as UrlScanner.Submit.Refused
        assertEquals("busy", busy.code); assertTrue(busy.retryAfterSeconds in 1..10)
        repeat(UrlScanner.DAILY_CAP) { now = now.plus(Duration.ofSeconds(11)); s.submit(link("https://c.example/")) }
        now = now.plus(Duration.ofSeconds(11))
        assertEquals("quota", (s.submit(link("https://d.example/")) as UrlScanner.Submit.Refused).code)
        now = now.plus(Duration.ofDays(1))
        assertTrue(s.submit(link("https://e.example/")) is UrlScanner.Submit.Ok)
    }

    @Test fun aRecentlyScannedAddressReusesTheNewestScan() {
        val f = Fake().apply { answers = { m, u -> if (m == "POST") 409 to """{"errors":[{"detail":"recently scanned"}]}""".toByteArray()
            else if ("/search" in u.toString()) 200 to """{"results":[{"task":{"uuid":"$id","url":"https://x.example/"}}]}""".toByteArray()
            else 500 to ByteArray(0) } }
        assertEquals(UrlScanner.Submit.Ok(id, "https://x.example/"), UrlScanner("acc", "tok", f).submit(link("https://x.example/")))
    }

    @Test fun resultPendingDoneAndScreenshot() {
        val report = """{"task":{"uuid":"$id","url":"https://bad.example/login","success":true,"status":"Finished","time":"2026-12-18T10:00:00Z"},
            "page":{"url":"https://evil.example/kbank/","domain":"evil.example","title":"K PLUS","country":"US"},
            "meta":{"processors":{"phishing":{"data":["Kasikornbank"]}}},
            "verdicts":{"overall":{"malicious":true,"categories":["Phishing"],"hasVerdicts":true}}}"""
        var done = false
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0)
        val f = Fake().apply { answers = { _, u -> when {
            "/result/" in u.toString() -> if (done) 200 to report.toByteArray() else 404 to ByteArray(0)
            "/screenshots/" in u.toString() -> 200 to png
            else -> 500 to ByteArray(0) } } }
        val s = UrlScanner("acc", "tok", f)
        assertEquals("pending", s.result(id)!!["status"]!!.jsonPrimitive.content)
        done = true
        val r = s.result(id)!!
        assertEquals("done", r["status"]!!.jsonPrimitive.content)
        assertEquals("https://evil.example/kbank/", r["finalUrl"]!!.jsonPrimitive.content)
        assertTrue(r["malicious"]!!.jsonPrimitive.boolean)
        assertEquals("/check/url/scan/$id/screenshot.png", r["screenshot"]!!.jsonPrimitive.content)
        assertNotNull(s.screenshot(id))
        assertTrue(f.calls.last().second.toString().endsWith("/screenshots/$id.png?resolution=mobile"))
        // Not a scan id: nothing is asked.
        val before = f.calls.size
        assertNull(s.result("../../accounts")); assertNull(s.screenshot("x")); assertEquals(before, f.calls.size)
    }

    @Test fun aFailedScanPassesCloudflaresErrorOn() {
        val failed = """{"task":{"uuid":"$id","success":false,"status":"finished","errors":[{"message":"Navigation timeout"},"second"]},"verdicts":{"overall":{"malicious":false}}}"""
        val f = Fake().apply { answers = { _, _ -> 200 to failed.toByteArray() } }
        val r = UrlScanner("acc", "tok", f).result(id)!!
        assertEquals("failed", r["status"]!!.jsonPrimitive.content)
        assertEquals("finished", r["scanStatus"]!!.jsonPrimitive.content)
        assertEquals(listOf("Navigation timeout", "second"), r["errors"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(kotlinx.serialization.json.JsonNull, r["screenshot"])
    }

    @Test fun aRefusedRescanShowsTheNewestEarlierScanOfTheSameSite() {
        val old = "11111111-2222-4333-8444-555555555555"
        val refused = """{"task":{"uuid":"$id","url":"https://www.wikipedia.org/","success":false,"status":"finished",
            "errors":[{"message":"Refusing to scan: hostname was recently scanned or too many scans to hostname in the last days."}]}}"""
        val good = """{"task":{"uuid":"$old","url":"https://www.wikipedia.org/","success":true,"status":"finished","time":"2026-12-20T09:00:00Z"},
            "page":{"url":"https://www.wikipedia.org/","domain":"www.wikipedia.org","title":"Wikipedia"},"verdicts":{"overall":{"malicious":false}}}"""
        val f = Fake().apply { answers = { _, u -> val s = u.toString(); when {
            s.endsWith("/result/$id") -> 200 to refused.toByteArray()
            s.endsWith("/result/$old") -> 200 to good.toByteArray()
            "/search" in s && "task.url" in java.net.URLDecoder.decode(s, Charsets.UTF_8) ->
                200 to """{"results":[{"task":{"uuid":"$id"}},{"task":{"uuid":"$old"}}]}""".toByteArray()
            else -> 200 to """{"results":[]}""".toByteArray() } } }
        val r = UrlScanner("acc", "tok", f).result(id)!!
        assertEquals("done", r["status"]!!.jsonPrimitive.content)
        assertTrue(r["reused"]!!.jsonPrimitive.boolean)
        assertEquals("Wikipedia", r["title"]!!.jsonPrimitive.content)
        assertEquals("/check/url/scan/$old/screenshot.png", r["screenshot"]!!.jsonPrimitive.content)
        assertEquals("2026-12-20T09:00:00Z", r["scannedAt"]!!.jsonPrimitive.content)

        // Any other failure stays a failure, and no earlier scan is looked for.
        val other = """{"task":{"uuid":"$id","url":"https://x.example/","success":false,"errors":["DNS Error"]}}"""
        val g = Fake().apply { answers = { _, _ -> 200 to other.toByteArray() } }
        assertEquals("failed", UrlScanner("acc", "tok", g).result(id)!!["status"]!!.jsonPrimitive.content)
        assertEquals(1, g.calls.size)
    }

    @Test fun aScanWithoutAPhoneScreenshotFallsBackToDesktop() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 1, 2)
        val f = Fake().apply { answers = { _, u -> if ("resolution=desktop" in u.toString()) 200 to png else 404 to "{}".toByteArray() } }
        val s = UrlScanner("acc", "tok", f)
        assertNotNull(s.screenshot(id))
        assertEquals(listOf("mobile", "desktop"), f.calls.map { it.second.toString().substringAfter("resolution=") })
        val none = Fake().apply { answers = { _, _ -> 404 to "{}".toByteArray() } }
        assertNull(UrlScanner("acc", "tok", none).screenshot(id))
    }

    @Test fun aGamblingPageIsMarked() {
        val byTitle = """{"task":{"uuid":"$id","success":true},"page":{"title":"สล็อตเว็บตรง ฝากถอนไม่มีขั้นต่ำ"},"verdicts":{"overall":{"malicious":false}}}"""
        val byCategory = """{"task":{"uuid":"$id","success":true},"page":{"title":"Welcome"},"meta":{"processors":{"domainCategories":{"data":[{"name":"play.example","isPrimary":true,"content":[{"id":99,"name":"Gambling"}]}]}}},"verdicts":{"overall":{"malicious":false}}}"""
        val plain = """{"task":{"uuid":"$id","success":true},"page":{"title":"Example Domain"},"verdicts":{"overall":{"malicious":false}}}"""
        for ((body, want) in listOf(byTitle to true, byCategory to true, plain to false)) {
            val f = Fake().apply { answers = { _, _ -> 200 to body.toByteArray() } }
            assertEquals(want, UrlScanner("acc", "tok", f).result(id)!!["gambling"]!!.jsonPrimitive.boolean)
        }
    }

    @Test fun aLoadingScreenIsNotCleanAndTheRenderedPageIsRead() {
        val result = """{"task":{"uuid":"$id","success":true},"page":{"title":"","domain":"x.example"},"lists":{"domains":["x.example","cdn.example"]},"verdicts":{"overall":{"malicious":false}}}"""
        fun run(dom: String): kotlinx.serialization.json.JsonObject {
            val f = Fake().apply { answers = { _, u -> if ("/dom/" in u.toString()) 200 to dom.toByteArray() else 200 to result.toByteArray() } }
            return UrlScanner("acc", "tok", f).result(id)!!
        }
        // A blank loading page: not "clean", "content: empty".
        val blank = run("""<html><head><script>var a=1</script></head><body><div class="loader"></div></body></html>""")
        assertEquals("empty", blank["content"]!!.jsonPrimitive.content)
        assertFalse(blank["gambling"]!!.jsonPrimitive.boolean)
        // The same page whose meta tags and text are about gambling: marked, even with an empty title.
        val seo = run("""<html><head><meta name="description" content="สล็อตเว็บตรง บาคาร่า คาสิโนออนไลน์ ฝากถอนไม่มีขั้นต่ำ"></head><body><div>Loading...</div></body></html>""")
        assertTrue(seo["gambling"]!!.jsonPrimitive.boolean)
        assertEquals("ok", seo["content"]!!.jsonPrimitive.content)
    }

    @Test fun gamblingSignsFromHostsAndTheFinalDomain() {
        assertTrue(UrlScanner.gamblingSigns(null, null, listOf("api.pgsoft-games.example", "static.jiligames.example"), emptyList(), emptyList()).isNotEmpty())
        assertTrue(UrlScanner.gamblingSigns(null, null, emptyList(), emptyList(), emptyList(), finalHost = "ufabet168.example").isNotEmpty())
        assertTrue(UrlScanner.gamblingSigns("bet365 login", null, emptyList(), emptyList(), emptyList()).isNotEmpty())
        // One mention is not enough; ordinary hosts are not gambling.
        assertTrue(UrlScanner.gamblingSigns(null, null, listOf("news.example", "cdn.example"), listOf("https://news.example/slot-machine-history"), emptyList()).isEmpty())
        assertTrue(UrlScanner.gamblingSigns("ข่าวเศรษฐกิจวันนี้", "<p>ราคาทองวันนี้</p>", listOf("www.pea.co.th"), emptyList(), emptyList()).isEmpty())
    }

    @Test fun categoryNamesComeFromContentNotFromTheHost() {
        val p = Json.parseToJsonElement(
            """{"domainCategories":{"data":[{"name":"play.example","isPrimary":true,"content":[{"id":99,"name":"Gambling"}],"inherited":{"content":[{"id":1,"name":"Entertainment"}]}}]},
               "urlCategories":{"data":[{"name":"https://ad.doubleclick.net/x","content":[{"id":2,"name":"Advertising"}]}]}}"""
        ).jsonObject
        assertEquals(listOf("Gambling", "Entertainment", "Advertising"), UrlScanner.categoryNames(p))
        assertTrue(UrlScanner.gamblingSigns(null, null, emptyList(), emptyList(), UrlScanner.categoryNames(p)).isNotEmpty())
    }

    @Test fun withoutADomTheWordsOfTheLinksAreRead() {
        val words = listOf("สมัครสมาชิก", "สล็อตเว็บตรง", "บาคาร่าออนไลน์", "ฝากถอนออโต้")
        assertEquals(1, UrlScanner.gamblingSigns("Home", null, emptyList(), emptyList(), emptyList(), linkWords = words).count { it.startsWith("links:") })
        // A news site with one link about a gambling story is not marked.
        assertTrue(UrlScanner.gamblingSigns("ข่าว", null, emptyList(), emptyList(), emptyList(), linkWords = listOf("ตำรวจทลายเว็บพนัน", "ราคาทอง", "กีฬา")).isEmpty())
    }

    @Test fun withoutADomABlankPageIsStillNotClean() {
        val dom400 = 400 to """{"errors":[{"title":"DOM not available to account."}]}""".toByteArray()
        fun run(page: String, links: String): kotlinx.serialization.json.JsonObject {
            val body = """{"task":{"uuid":"$id","success":true},"page":$page,"data":{"links":$links},"verdicts":{"overall":{"malicious":false}}}"""
            val f = Fake().apply { answers = { _, u -> if ("/dom/" in u.toString()) dom400 else 200 to body.toByteArray() } }
            return UrlScanner("acc", "tok", f).result(id)!!
        }
        assertEquals("empty", run("""{"title":""}""", "[]")["content"]!!.jsonPrimitive.content)
        assertEquals("ok", run("""{"title":"ราคาทองวันนี้"}""", """[{"href":"https://a.example/","text":"หน้าแรก"}]""")["content"]!!.jsonPrimitive.content)
        val g = run("""{"title":"Home"}""", """[{"href":"/r","text":"สมัครสล็อต"},{"href":"/b","text":"บาคาร่า"},{"href":"/w","text":"ฝากถอนออโต้"}]""")
        assertTrue(g["gambling"]!!.jsonPrimitive.boolean)
    }

    @Test fun anotherPageOfTheSameSiteIsNotReused() {
        val refused = """{"task":{"uuid":"$id","url":"https://bit.ly/abc","success":false,"errors":[{"message":"Refusing to scan: hostname was recently scanned"}]}}"""
        val f = Fake().apply { answers = { _, u -> if ("/result/" in u.toString()) 200 to refused.toByteArray() else 200 to """{"results":[]}""".toByteArray() } }
        assertEquals("failed", UrlScanner("acc", "tok", f).result(id)!!["status"]!!.jsonPrimitive.content)
        val searches = f.calls.filter { "/search" in it.second.toString() }.map { java.net.URLDecoder.decode(it.second.toString(), Charsets.UTF_8) }
        assertTrue(searches.all { "task.url" in it })   // no "page.domain" search for a path other than "/"
    }

    @Test fun theApiOffersTheScanOnlyWhenConfigured() {
        val feeds = FeedStore(null).also { it.reload() }
        val off = CheckApi(null, feeds, RateLimiter(100))
        assertEquals(503, off.handle("POST", "/check/url/scan", """{"url":"https://x.example/"}""".toByteArray(), "ip").status)
        val res = off.handle("POST", "/check/url", """{"url":"https://x.example/"}""".toByteArray(), "ip")
        assertEquals("not_requested", res.body!!.jsonObject["checks"]!!.jsonObject["destination"]!!.jsonPrimitive.content)

        val f = Fake().apply { answers = { _, _ -> 200 to """{"uuid":"$id"}""".toByteArray() } }
        val on = CheckApi(null, feeds, RateLimiter(100), scanner = UrlScanner("acc", "tok", f))
        val c = on.handle("POST", "/check/url", """{"url":"https://x.example/"}""".toByteArray(), "ip")
        assertEquals("available", c.body!!.jsonObject["checks"]!!.jsonObject["destination"]!!.jsonPrimitive.content)
        val sub = on.handle("POST", "/check/url/scan", """{"url":"https://x.example/a?b=c"}""".toByteArray(), "ip")
        assertEquals(200, sub.status)
        val o = Json.parseToJsonElement(sub.body.toString()).jsonObject
        assertEquals(id, o["scan"]!!.jsonPrimitive.content); assertEquals("https://x.example/a", o["sentUrl"]!!.jsonPrimitive.content)
        assertEquals(404, on.handle("GET", "/check/url/scan/not-an-id", ByteArray(0), "ip").status)
    }
}

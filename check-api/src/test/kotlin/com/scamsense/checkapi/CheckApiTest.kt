package com.scamsense.checkapi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The API without a model (as when the model is missing on the server) and without lists. */
class CheckApiTest {
    private val api = CheckApi(null, FeedStore(null).also { it.reload() }, RateLimiter(1000))
    private fun post(path: String, body: String) = api.handle("POST", path, body.toByteArray(), "1.2.3.4")
    private fun obj(r: CheckApi.Response) = r.body!!.jsonObject

    @Test fun healthSaysTheModelIsMissing() {
        val h = obj(api.handle("GET", "/health", ByteArray(0), "x"))
        assertEquals("missing", h["model"]!!.jsonPrimitive.content)
        assertEquals("unavailable", h["feeds"]!!.jsonPrimitive.content)
    }

    @Test fun theOriginalEndpointKeepsItsShape() {
        val r = post("/check", """{"text":"https://bit.ly/3AbCd"}""")
        assertEquals(200, r.status)
        val o = obj(r)
        for (k in listOf("type", "level", "score", "block", "summary", "signals", "advice", "scamType", "urls", "phones", "ai", "elapsedMs", "engine")) assertTrue(k, k in o)
        assertEquals("link", o["type"]!!.jsonPrimitive.content)
        assertEquals("phone", obj(post("/check", """{"text":"0812345678"}"""))["type"]!!.jsonPrimitive.content)
        assertEquals("missing", o["ai"]!!.jsonObject["state"]!!.jsonPrimitive.content)
    }

    @Test fun urlEndpoint() {
        val o = obj(post("/check/url", """{"url":"https://bit.ly/3AbCd"}"""))
        assertEquals("suspicious", o["verdict"]!!.jsonPrimitive.content)
        assertEquals("null", o["score"].toString())
        assertEquals("not_requested", o["checks"]!!.jsonObject["destination"]!!.jsonPrimitive.content)
        val r = post("/check/url", """{"url":"https://a.example https://b.example"}""")
        assertEquals(422, r.status); assertEquals("multiple_links", obj(r)["reason"]!!.jsonPrimitive.content)
        assertEquals(400, post("/check/url", """{"text":"x"}""").status)
        assertEquals("disabled", obj(post("/check/url", """{"url":"example.org","inspect":true}"""))["checks"]!!.jsonObject["destination"]!!.jsonPrimitive.content)
    }

    @Test fun messageEndpointChecksEachLinkWithoutCountingItTwice() {
        val dir = Files.createTempDirectory("feeds").toFile()
        File(dir, "phishtank.csv").writeText("phish_id,url\n1,https://phish.example/login\n") // test fixture
        val withList = CheckApi(null, FeedStore(dir).also { it.reload() }, RateLimiter(1000))
        val plain = obj(api.handle("POST", "/check/message", """{"text":"สวัสดีค่ะ ดูรายละเอียดที่ https://phish.example/login"}""".toByteArray(), "x"))
        val listed = obj(withList.handle("POST", "/check/message", """{"text":"สวัสดีค่ะ ดูรายละเอียดที่ https://phish.example/login"}""".toByteArray(), "x"))
        assertEquals(plain["score"], listed["score"])
        assertEquals("dangerous", listed["level"]!!.jsonPrimitive.content)
        assertEquals(1, listed["links"]!!.jsonArray.size)
        assertFalse(plain["listedLink"]!!.jsonPrimitive.content.toBoolean())
    }

    @Test fun phoneEndpoint() {
        assertEquals("phone", obj(post("/check/phone", """{"text":"02-123-4567"}"""))["type"]!!.jsonPrimitive.content)
    }

    @Test fun limitsAndErrors() {
        assertEquals(404, post("/nope", "{}").status)
        assertEquals(405, api.handle("GET", "/check/url", ByteArray(0), "x").status)
        assertEquals(400, post("/check/url", "not json").status)
        assertEquals(413, post("/check/message", "x".repeat(CheckApi.MAX_BODY_BYTES + 1)).status)
        val tight = CheckApi(null, FeedStore(null), RateLimiter(1))
        assertEquals(200, tight.handle("POST", "/check/url", """{"url":"example.org"}""".toByteArray(), "ip").status)
        assertEquals(429, tight.handle("POST", "/check/url", """{"url":"example.org"}""".toByteArray(), "ip").status)
    }

    @Test fun linkChecksNeverOpenTheLinkOrUseTheModel() {
        // No model is loaded at all here, and the answer is complete.
        val o = obj(post("/check/url", """{"url":"https://www.scb.co.th/"}"""))
        assertEquals("no_known_risk", o["verdict"]!!.jsonPrimitive.content)
        assertEquals("completed", o["checks"]!!.jsonObject["structure"]!!.jsonPrimitive.content)
        assertTrue(Json.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), o).contains("engineVersion"))
    }

    @Test fun oneBoxSortsItOut() {
        assertEquals("link", obj(post("/check/auto", """{"text":"  https://bit.ly/3AbCd "}"""))["kind"]!!.jsonPrimitive.content)
        assertEquals("phone", obj(post("/check/auto", """{"text":"02-123-4567"}"""))["kind"]!!.jsonPrimitive.content)
        // A message with a link and a number: the message, each link and each number.
        val m = obj(post("/check/auto", """{"text":"ด่วน บัญชีถูกระงับ ยืนยันที่ https://bit.ly/3AbCd หรือโทร 02-123-4567 และ www.scb.co.th"}"""))
        assertEquals("message", m["kind"]!!.jsonPrimitive.content)
        val r = m["result"]!!.jsonObject
        assertEquals(2, r["links"]!!.jsonArray.size)
        assertEquals(1, r["phoneChecks"]!!.jsonArray.size)
        // A bare word is not a link. (A lone "1.500" is read as a number, as the original /check reads it.)
        assertEquals("message", obj(post("/check/auto", """{"text":"สวัสดี"}"""))["kind"]!!.jsonPrimitive.content)
    }
}

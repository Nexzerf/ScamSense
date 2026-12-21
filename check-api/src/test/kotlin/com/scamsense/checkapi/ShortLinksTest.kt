package com.scamsense.checkapi

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

/** No network: the short-link services' answers are made up. */
class ShortLinksTest {
    private fun link(s: String) = (UrlInput.parse(s) as LinkInput.Ok).link
    private fun resolver(map: Map<String, Triple<Int, String?, String>>, asked: MutableList<String> = ArrayList()) =
        ShortLinks(get = { u: URI -> asked += u.toString(); map[u.toString()] ?: Triple(404, null, "") })

    @Test fun followsRedirectsOnlyThroughShortLinkServices() {
        val asked = ArrayList<String>()
        val s = resolver(mapOf(
            "https://bit.ly/abc" to Triple(301, "https://tinyurl.com/xyz", ""),
            "https://tinyurl.com/xyz" to Triple(302, "https://evil-bank.example/login?u=1", ""),
        ), asked)
        val e = s.expand(link("https://bit.ly/abc"))!!
        assertEquals("https://evil-bank.example/login?u=1", e.finalUrl)
        assertEquals(2, e.hops.size)
        // The destination itself is never contacted.
        assertEquals(listOf("https://bit.ly/abc", "https://tinyurl.com/xyz"), asked)
    }

    @Test fun metaRefreshLoopsAndUnknownHosts() {
        val s = resolver(mapOf(
            "https://cutt.ly/a" to Triple(200, null, """<html><meta http-equiv="refresh" content="0; url=https://shop.example/p"></html>"""),
            "https://is.gd/x" to Triple(301, "https://is.gd/y", ""),
            "https://is.gd/y" to Triple(301, "https://is.gd/x", ""),
        ))
        assertEquals("https://shop.example/p", s.expand(link("https://cutt.ly/a"))!!.finalUrl)
        assertNull(s.expand(link("https://is.gd/x")))           // loop
        assertNull(s.expand(link("https://www.pea.co.th/")))    // not a short link: nothing is asked
        assertNull(s.expand(link("https://rb.gy/zz")))          // 404
    }

    @Test fun theDestinationIsCheckedInsteadOfTheShortLink() {
        val s = resolver(mapOf("https://bit.ly/abc" to Triple(301, "https://ufabet888.example/promo", "")))
        val svc = UrlRiskService(FeedStore(null).also { it.reload() }, shortLinks = s)
        val r = svc.check(link("https://bit.ly/abc"))
        assertEquals("ufabet888.example", r.link.asciiHost)
        assertEquals("suspicious", r.verdict)
        assertTrue(r.evidence.any { it.code == "short_link_expanded" })
        assertTrue(r.evidence.any { it.code == "gambling_name" })
        assertFalse(r.evidence.any { it.title.startsWith("ลิงก์ย่อ ซ่อน") })
        val j = r.toJson("t").jsonObject
        assertEquals("bit.ly/abc", j["shortLink"]!!.jsonObject["from"]!!.jsonPrimitive.content)
        assertEquals("https://ufabet888.example/promo", j["scanUrl"]!!.jsonPrimitive.content)
        // A short link that can't be followed is still checked as a short link.
        assertEquals("suspicious", svc.check(link("https://bit.ly/unknown")).verdict)
    }

    @Test fun gamblingWordsAreWholePartsOfTheName() {
        fun g(u: String) = UrlRiskService.gamblingWord(link(u))
        assertEquals("ufabet" to true, g("https://ufabet.example/"))
        assertEquals("pgslot" to true, g("https://pgslot-auto.example/"))
        assertEquals("bet" to true, g("https://my-bet.example/"))
        assertEquals("slot" to false, g("https://shop.example/game/slot"))
        assertNull(g("https://alphabet.example/"))
        assertNull(g("https://timeslot-booking.example/"))
        assertNull(g("https://www.pea.co.th/"))
    }
}

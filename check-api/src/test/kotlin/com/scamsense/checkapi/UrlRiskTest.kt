package com.scamsense.checkapi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UrlRiskTest {
    private val noFeeds = FeedStore(null).also { it.reload() }
    private fun report(s: String, feeds: FeedStore = noFeeds, inspect: Boolean = false) =
        UrlRiskService(feeds).check((UrlInput.parse(s) as LinkInput.Ok).link, inspect)
    private fun codes(r: UrlRiskService.Report) = r.evidence.map { it.code }.toSet()

    @Test fun anApkOrABrandLookAlikeIsDangerous() {
        assertEquals("dangerous", report("https://example.org/app.apk").verdict)
        val r = report("https://kbank-verify.example/login")
        assertEquals("dangerous", r.verdict); assertTrue("brand_lookalike" in codes(r))
    }

    @Test fun mixedConfusableScriptsAreDangerousAThaiNameIsNot() {
        assertEquals("dangerous", report("https://аpple.example/").verdict) // Cyrillic а
        val thai = report("https://ไทย.example/")
        assertTrue("idn" in codes(thai)); assertTrue(thai.verdict != "dangerous")
    }

    @Test fun aShortenerAloneIsSuspicious() {
        assertEquals("suspicious", report("https://bit.ly/3AbCd").verdict)
        assertEquals("suspicious", report("https://user@example.org/").verdict)
    }

    @Test fun anOfficialDomainIsEvidenceNotAGuarantee() {
        val r = report("https://www.pea.co.th/")
        assertEquals("no_known_risk", r.verdict)
        assertTrue("official_domain" in codes(r))
        assertTrue(r.advice.none { "ปลอดภัย 100" in it })
        assertEquals("no_known_risk", report("https://efiling.rd.go.th/").verdict)
    }

    @Test fun anUnconfirmedListEntryIsNotUsed() {
        // In the list, but its own page could not be checked (verified = no): no "official" evidence at all.
        val r = report("https://www.scb.co.th/")
        assertTrue("official_domain" !in codes(r))
        assertEquals("unknown", r.verdict)
    }

    @Test fun aPlatformWhereAnyoneCanPublishIsNeverGreenByItself() {
        assertEquals("unknown", report("https://shopee.co.th/some-shop").verdict)
        val gh = report("https://scb-th.github.io/")
        assertTrue("shared_platform" in codes(gh)); assertTrue(gh.verdict != "no_known_risk")
    }

    @Test fun nothingCheckableMeansUnknownNotGreen() {
        val r = report("https://plain-unknown-site.example/")
        assertEquals("unknown", r.verdict)
        assertEquals("unavailable", r.checks["feeds"])
    }

    @Test fun destinationIsNeverOpened() {
        assertEquals("not_requested", report("https://example.org/").checks["destination"])
        assertEquals("disabled", report("https://example.org/", inspect = true).checks["destination"])
    }

    @Test fun aListedLinkIsDangerousAndOnlyThatLink() {
        val dir = Files.createTempDirectory("feeds").toFile()
        File(dir, "phishtank.csv").writeText("phish_id,url\n1,https://phish.example/login\n") // test fixture, not real data
        val feeds = FeedStore(dir).also { it.reload() }
        val hit = report("https://PHISH.example/login", feeds)
        assertEquals("dangerous", hit.verdict); assertTrue("feed_phishing" in codes(hit))
        assertEquals("completed", hit.checks["feeds"])
        // A path is not widened to the whole domain.
        assertTrue("feed_phishing" !in codes(report("https://phish.example/other", feeds)))
    }

    @Test fun cleanStructureWithFreshListsIsNoKnownRisk() {
        val dir = Files.createTempDirectory("feeds").toFile()
        File(dir, "phishtank.csv").writeText("phish_id,url\n1,https://phish.example/login\n")
        File(dir, "urlhaus.csv").writeText("# test fixture\n1,2026-12-17,\"http://malware.example/x.exe\",online,,malware_download,,,\n")
                val feeds = FeedStore(dir).also { it.reload() }
        assertEquals("completed", feeds.coverage())
        assertEquals("no_known_risk", report("https://plain-unknown-site.example/", feeds).verdict)
        assertEquals("dangerous", report("http://malware.example/x.exe", feeds).verdict)
    }

    // Shapes seen in the OpenPhish feed (see eval/LINK-ACCURACY.md), with made-up names.
    @Test fun aBrandOnSomeoneElsesDomainIsSuspicious() {
        for (u in listOf("https://www.roblox.com.et/users/1/profile", "https://binance-psi-example.vercel.app/", "http://www.whatsapp.blogspot.com/")) {
            val r = report(u)
            assertTrue("$u ${codes(r)}", "brand_elsewhere" in codes(r)); assertEquals(u, "suspicious", r.verdict)
        }
        // The brand's own domains, and its country domains, are not.
        for (u in listOf("https://www.roblox.com/", "https://www.amazon.co.jp/", "https://www.google.co.th/", "https://sites.google.com/view/x",
                "https://apps.apple.com/th/app/x/id1", "https://www.facebook.com/x", "https://www.metachart.example/")) {
            assertTrue("$u ${codes(report(u))}", "brand_elsewhere" !in codes(report(u)))
        }
    }

    @Test fun aMachineMadeNameOnAFreeHostIsSuspicious() {
        for (u in listOf("https://kgdrfrps1-oanoeoj-7423287-x1xodxq7.pages.dev/", "http://jdsyvz34z-13557584-z0it21l.pages.dev/")) {
            val r = report(u)
            assertTrue("$u ${codes(r)}", "random_name" in codes(r)); assertEquals("suspicious", r.verdict)
        }
        for (u in listOf("https://my-family-recipes.pages.dev/", "http://rickspringfieldandus.blogspot.com/", "https://docs-site-v2.vercel.app/")) {
            assertTrue("$u ${codes(report(u))}", "random_name" !in codes(report(u)))
        }
    }

    @Test fun aLureWordOnAFreeHostIsSuspicious() {
        val r = report("https://www.verification-compliance-center.vercel.app/")
        assertTrue("lure_word" in codes(r)); assertEquals("suspicious", r.verdict)
        // Not on the site's own domain, and not a word inside another word.
        assertTrue("lure_word" !in codes(report("https://account.example.co.th/")))
        assertTrue("lure_word" !in codes(report("https://supportive-friends.pages.dev/")))
    }

    @Test fun aSiteOnAFreeHostIsNeverNoKnownRisk() {
        val dir = Files.createTempDirectory("feeds").toFile()
        File(dir, "phishtank.csv").writeText("phish_id,url\n1,https://phish.example/login\n")
        File(dir, "urlhaus.csv").writeText("# test fixture\n1,2026-12-17,\"http://malware.example/x.exe\",online,,malware_download,,,\n")
        val feeds = FeedStore(dir).also { it.reload() }
        assertEquals("completed", feeds.coverage())
        assertEquals("unknown", report("https://my-family-recipes.pages.dev/", feeds).verdict)
        assertEquals("no_known_risk", report("https://plain-unknown-site.example/", feeds).verdict)
    }
}

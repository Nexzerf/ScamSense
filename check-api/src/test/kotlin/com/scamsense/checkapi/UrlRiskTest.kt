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
}

package com.scamsense.app.guard

import com.scamsense.app.guard.LinkGuardPolicy.Verdict
import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.ScamAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkGuardTest {

    private val analyzer = ScamAnalyzer()
    private fun verdictOf(url: String, flagged: FlaggedLinks.Entry? = null): Verdict {
        val level = (analyzer.analyze(CheckType.LINK, url) as? AnalysisOutcome.Success)?.result?.level
        return LinkGuardPolicy.decide(level, flagged)
    }

    @Test fun theSameLinkIsRecognisedHoweverItIsWritten() {
        val k = LinkGuardPolicy.key("https://www.KBank-Verify.xyz/login/")
        assertEquals("kbank-verify.xyz/login", k)
        assertEquals(k, LinkGuardPolicy.key("http://kbank-verify.xyz/login#top"))
        assertEquals(k, LinkGuardPolicy.key("kbank-verify.xyz/login"))
        assertEquals("bit.ly/3abc?x=1", LinkGuardPolicy.key("https://bit.ly/3abc?x=1"))
        assertNull(LinkGuardPolicy.key("https://"))
        assertNull(LinkGuardPolicy.key("not a link"))
    }

    @Test fun aLinkFromAScamMessageIsBlockedEvenIfItLooksHarmless() {
        val fromScam = FlaggedLinks.Entry("example.com", 0L, dangerous = true, from = "ข้อความ · KBank")
        assertEquals(Verdict.BLOCK, LinkGuardPolicy.decide(RiskLevel.SAFE, fromScam))
        assertEquals(Verdict.WARN, LinkGuardPolicy.decide(RiskLevel.SAFE, fromScam.copy(dangerous = false)))
        assertEquals(Verdict.BLOCK, LinkGuardPolicy.decide(RiskLevel.DANGEROUS, null))
        assertEquals(Verdict.WARN, LinkGuardPolicy.decide(RiskLevel.SUSPICIOUS, null))
        assertEquals(Verdict.OPEN, LinkGuardPolicy.decide(RiskLevel.SAFE, null))
        assertEquals(Verdict.OPEN, LinkGuardPolicy.decide(null, null))
        assertEquals(10, LinkGuardPolicy.holdSeconds(Verdict.BLOCK))
    }

    /** Everyday links must open with nothing in the way, or people turn the feature off. */
    @Test fun everydayLinksOpenStraightAway() {
        for (u in listOf(
            "https://www.google.com/search?q=weather", "https://www.youtube.com/watch?v=abc123", "https://line.me/R/ti/p/@kbank",
            "https://www.kasikornbank.com/th/personal", "https://www.scb.co.th/th/personal-banking.html", "https://krungthai.com/th",
            "https://shopee.co.th/product/123/456", "https://www.lazada.co.th/", "https://th.wikipedia.org/wiki/กรุงเทพมหานคร",
            "https://www.thairath.co.th/news/local/2800000", "https://www.facebook.com/somepage", "https://www.ktc.co.th/",
        )) assertEquals(u, Verdict.OPEN, verdictOf(u))
    }

    @Test fun lookAlikeBankAndRawAddressLinksAreStopped() {
        for (u in listOf("http://kbank-verify.xyz/login", "http://scb-th-update.top/otp", "http://203.150.1.20/ktb/login.php"))
            assertTrue(u, verdictOf(u) != Verdict.OPEN)
    }

    @Test fun browserWarningOnlySoonAfterAScamMessageAndNotTwiceInAMinute() {
        val msgAt = 1_000_000L
        assertTrue(LinkGuardPolicy.shouldWarnBrowser(msgAt + 60_000, msgAt, 0, 0, linkGuardActive = false))
        assertFalse("link checking already covers it", LinkGuardPolicy.shouldWarnBrowser(msgAt + 60_000, msgAt, 0, 0, linkGuardActive = true))
        assertFalse("too late", LinkGuardPolicy.shouldWarnBrowser(msgAt + 31 * 60_000L, msgAt, 0, 0, false))
        assertFalse("no message", LinkGuardPolicy.shouldWarnBrowser(msgAt, null, 0, 0, false))
        assertFalse("snoozed", LinkGuardPolicy.shouldWarnBrowser(msgAt + 60_000, msgAt, msgAt + 600_000, 0, false))
        assertFalse("just warned", LinkGuardPolicy.shouldWarnBrowser(msgAt + 60_000, msgAt, 0, msgAt + 30_000, false))
    }

    @Test fun linksGoOnToTheBrowserInUseBefore() {
        assertEquals("org.mozilla.firefox", LinkGuardPolicy.pickBrowser("org.mozilla.firefox", listOf("com.android.chrome", "org.mozilla.firefox")))
        assertEquals("com.android.chrome", LinkGuardPolicy.pickBrowser("gone.browser", listOf("com.sec.android.app.sbrowser", "com.android.chrome")))
        assertEquals("com.sec.android.app.sbrowser", LinkGuardPolicy.pickBrowser(null, listOf("com.sec.android.app.sbrowser")))
        assertNull(LinkGuardPolicy.pickBrowser(null, emptyList()))
    }

    @Test fun caregiverSmsNamesTheSiteAndTheMessage() {
        val t = com.scamsense.app.ui.alert.LinkCheckActivity.caregiverMessage("kbank-verify.xyz", "ข้อความ · KBank", 0L)
        assertTrue(t, "kbank-verify.xyz" in t && "KBank" in t && t.startsWith("OnTumMai แจ้งเตือน"))
    }
}

package com.scamsense.checkapi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.time.Duration
import java.time.Instant

/** No network: registry answers are made up, in the RDAP shape the real registries returned (2026-12-18). */
class DomainAgeTest {
    private val now = Instant.parse("2026-12-18T00:00:00Z")
    private fun rdap(date: String) = """{"objectClassName":"domain","ldhName":"x","events":[
        {"eventAction":"registration","eventDate":"$date"},{"eventAction":"expiration","eventDate":"2030-01-01T00:00:00Z"}]}"""

    private fun age(answers: Map<String, Pair<Int, String>>, asked: MutableList<URI> = ArrayList()) =
        DomainAge(get = { u -> asked += u; answers[u.toString()] ?: (404 to "") }, clock = { now })

    @Test fun bundledBootstrapKnowsThaiAndCommonDomains() {
        val m = DomainAge.parseBootstrap(DomainAge.bundledBootstrap())
        assertEquals("https://rdap.thains.co.th/", m["th"])
        assertEquals("https://rdap.verisign.com/com/v1/", m["com"])
        assertTrue(m.size > 500)
    }

    @Test fun registrationDateNotRegisteredAndFailures() {
        val asked = ArrayList<URI>()
        val a = age(mapOf(
            "https://rdap.thains.co.th/domain/pea.co.th" to (200 to rdap("2003-02-19T17:00:00.000Z")),
            "https://rdap.verisign.com/com/v1/domain/down.com" to (503 to ""),
            "https://rdap.verisign.com/com/v1/domain/odd.com" to (200 to """{"events":[]}"""),
        ), asked)
        assertEquals(DomainAge.Result.Registered(Instant.parse("2003-02-19T17:00:00Z")), a.lookup("PEA.co.th"))
        assertEquals(DomainAge.Result.NotRegistered, a.lookup("never-registered.com"))
        assertEquals(DomainAge.Result.Unavailable("http_503"), a.lookup("down.com"))
        assertEquals(DomainAge.Result.Unavailable("no_date"), a.lookup("odd.com"))
        assertEquals(DomainAge.Result.Unavailable("no_rdap_server"), a.lookup("example.invalidtld"))
        // Only the domain is sent, and an answer is cached.
        assertEquals(URI("https://rdap.thains.co.th/domain/pea.co.th"), asked.first())
        val before = asked.size; a.lookup("pea.co.th"); assertEquals(before, asked.size)
    }

    @Test fun offsetDatesParse() {
        assertEquals(Instant.parse("2014-05-21T11:42:02Z"), DomainAge.registration(rdap("2014-05-21T11:42:02.0Z")))
        assertEquals(Instant.parse("2020-01-01T00:00:00Z"), DomainAge.registration(rdap("2020-01-01T07:00:00+07:00")))
    }

    @Test fun linkVerdictsUseTheAge() {
        val noFeeds = FeedStore(null).also { it.reload() }
        val a = age(mapOf(
            "https://rdap.verisign.com/com/v1/domain/brand-new-shop.com" to (200 to rdap(now.minus(Duration.ofDays(5)).toString())),
            "https://rdap.verisign.com/com/v1/domain/old-shop.com" to (200 to rdap("2011-03-01T00:00:00Z")),
            "https://rdap.verisign.com/com/v1/domain/flaky.com" to (500 to ""),
        ))
        val svc = UrlRiskService(noFeeds, domainAge = a, clock = { now })
        fun r(u: String) = svc.check((UrlInput.parse(u) as LinkInput.Ok).link)

        val fresh = r("https://brand-new-shop.com/promo")
        assertEquals("suspicious", fresh.verdict); assertTrue(fresh.evidence.any { it.code == "domain_new" })
        // No list could be checked here, but a domain registered 15 years ago with nothing else wrong is not "unknown".
        val old = r("https://old-shop.com/")
        assertEquals("no_known_risk", old.verdict); assertEquals("completed", old.checks["domainAge"])
        assertTrue(r("https://never-registered-zz.com/").evidence.any { it.code == "domain_unregistered" })
        val flaky = r("https://flaky.com/")
        assertEquals("unknown", flaky.verdict); assertEquals("unavailable", flaky.checks["domainAge"])
        // Not asked for a shared platform, an IP, or a confirmed official domain.
        assertEquals("not_applicable", r("https://someone.github.io/").checks["domainAge"])
        assertEquals("not_applicable", r("http://203.0.113.7/").checks["domainAge"])
        assertEquals("not_applicable", r("https://www.pea.co.th/").checks["domainAge"])
    }
}

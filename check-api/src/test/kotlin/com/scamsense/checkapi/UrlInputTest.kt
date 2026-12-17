package com.scamsense.checkapi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlInputTest {
    private fun ok(s: String) = (UrlInput.parse(s) as LinkInput.Ok).link
    private fun refused(s: String) = (UrlInput.parse(s) as LinkInput.Refused).code

    @Test fun hostIsTheRealHostNotTheUserInfo() {
        val l = ok("https://www.kasikornbank.com@evil.example/login")
        assertEquals("evil.example", l.asciiHost)
        assertTrue(l.hasUserInfo)
        assertEquals("/login", l.rest)
    }

    @Test fun noSchemeIsReadAsHttps() {
        val l = ok("example.org/a?b=1")
        assertEquals("https", l.scheme); assertTrue(l.schemeAssumed); assertEquals("/a?b=1", l.rest)
    }

    @Test fun thaiSecondLevelAndPrivateSuffixes() {
        assertEquals("rd.go.th", ok("https://efiling.rd.go.th/x").registrableDomain)
        assertEquals("scb.co.th", ok("https://www.scb.co.th/").registrableDomain)
        val gh = ok("https://someone.github.io/bank")
        assertEquals("someone.github.io", gh.registrableDomain)
        assertEquals("github.io", gh.sharedPlatform)
        assertNull(ok("https://www.scb.co.th/").sharedPlatform)
    }

    @Test fun idnIsShownInUnicodeAndCheckedInAscii() {
        val l = ok("https://ไทย.example/")
        assertEquals("xn--o3cw4h.example", l.asciiHost)
        assertEquals("ไทย.example", l.displayHost)
        assertEquals("xn--o3cw4h.example", ok("https://XN--O3CW4H.example").asciiHost)
    }

    @Test fun addressesInAllTheirForms() {
        assertTrue(ok("http://192.168.1.1/").ipLiteral)
        assertTrue(ok("http://3232235777/").ipLiteral)
        assertTrue(ok("http://0x7f.1/").ipLiteral)
        assertTrue(ok("http://[::1]:8080/").ipLiteral)
        assertEquals(8080, ok("http://[::1]:8080/").port)
    }

    @Test fun portsAndHostPortWithoutScheme() {
        assertEquals(8443, ok("example.org:8443/x").port)
        assertEquals("invalid_host", refused("localhost:8080"))
        assertEquals("invalid_host", refused("https://example.org:99999/"))
    }

    @Test fun oneLinkOnly() {
        assertEquals("empty", refused("   "))
        assertEquals("multiple_links", refused("https://a.example https://b.example"))
        assertEquals("not_a_link", refused("บัญชีของคุณถูกระงับ กดลิงก์ bit.ly/abc"))
        assertEquals("not_a_link", refused("name@example.org"))
        assertEquals("too_long", refused("https://example.org/" + "a".repeat(2100)))
    }

    @Test fun otherSchemesAreRefused() {
        assertEquals("unsupported_scheme", refused("javascript:alert(1)"))
        assertEquals("unsupported_scheme", refused("data:text/html,hi"))
        assertEquals("unsupported_scheme", refused("ftp://example.org/"))
        assertEquals("unsupported_scheme", refused("intent://scan#Intent;end"))
    }

    @Test fun hiddenHostsAreRefused() {
        assertEquals("invalid_host", refused("https://ex%61mple.org/"))
        // A backslash before "@" is read as "/" by browsers: never report the part before it as the host.
        val p = UrlInput.parse("https://example.org\\@evil.example/")
        assertFalse(p is LinkInput.Ok && p.link.asciiHost == "example.org")
    }

    @Test fun pathAndQueryAreKeptAsTyped() {
        assertEquals("/a%2Fb?x=%41&y=ไทย", ok("https://example.org/a%2Fb?x=%41&y=ไทย").rest)
    }
}

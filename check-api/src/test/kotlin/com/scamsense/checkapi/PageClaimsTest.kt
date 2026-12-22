package com.scamsense.checkapi

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

/** Titles and sites here are made up; how often the rule is right on real pages is in eval/LINK-ACCURACY.md. */
class PageClaimsTest {
    private val fresh: (String) -> Long? = { 5 }
    private val old: (String) -> Long? = { 4000 }
    private val unknown: (String) -> Long? = { null }

    @Test fun aNewSiteActingAsABankOrAgencyIsNamed() {
        for ((t, u, who) in listOf(
            Triple("KBank - เข้าสู่ระบบ", "https://k-online-example.com/", "ธนาคารกสิกรไทย"),
            Triple("สินเชื่อกรุงไทย อนุมัติไว สมัครเลย", "https://loan-fast-example.com/", "ธนาคารกรุงไทย"),
            Triple("ไปรษณีย์ไทย", "https://parcel-example.com/pay", "ไปรษณีย์ไทย"),
            Triple("กรมที่ดิน | ยืนยันตัวตน", "https://land-example.com/", "กรมที่ดิน"),
            Triple("Official Notice from Facebook", "https://notice-example.com/", "Facebook"),
        )) assertEquals(t, who, PageClaims.impersonates(t, u, fresh))
        // A free host is enough without an age; an unknown age needs a TLD scammers favour.
        assertEquals("ธนาคารไทยพาณิชย์", PageClaims.impersonates("SCB Login", "https://abc.pages.dev/", unknown))
        assertEquals("ธนาคารไทยพาณิชย์", PageClaims.impersonates("SCB Login", "https://abc.top/", unknown))
        assertNull(PageClaims.impersonates("SCB Login", "https://abc-example.com/", unknown))
    }

    @Test fun theRealSitesAndTheirOldPartnersAreNot() {
        assertNull(PageClaims.impersonates("KBank - เข้าสู่ระบบ", "https://online.kasikornbank.com/login", fresh))
        assertNull(PageClaims.impersonates("AIS | myAIS Login", "https://www.ais.th/", fresh))
        assertNull(PageClaims.impersonates("กรมสรรพากร ยืนยันตัวตน", "https://efiling.rd.go.th/", fresh))
        assertNull(PageClaims.impersonates("แจ้งย้าย กรมที่ดิน ลงทะเบียน", "https://city.go.th/", fresh))
        assertNull(PageClaims.impersonates("Krungthai-AXA เข้าสู่ระบบ", "https://partner-example.com/", old))
    }

    @Test fun writingAboutABrandIsNotPosingAsIt() {
        for (t in listOf("วิธีสมัคร KBank ออนไลน์", "รีวิวสินเชื่อกรุงไทย ดีไหม", "ข่าว ธนาคารออมสิน บัญชีถูกระงับ", "เตือนภัย SMS ปลอม ไปรษณีย์ไทย ติดตามพัสดุ",
            "Netflix Clone", "How to verify your Facebook account", "ร้านกาแฟหน้าธนาคารกรุงเทพ เปิดใหม่ บรรยากาศดี", "เทศบาลกรุงเทพมหานคร ลงทะเบียน"))
            assertNull(t, PageClaims.impersonates(t, "https://my-blog-example.com/", fresh))
        // Whole words only: "scbd" and "raise" are not SCB and AIS.
        assertNull(PageClaims.impersonates("SCBD login", "https://x-example.com/", fresh))
        assertNull(PageClaims.impersonates("Raise account", "https://x-example.com/", fresh))
        assertNull(PageClaims.impersonates(null, "https://x-example.com/", fresh))
    }

    @Test fun theAgeIsAskedOnlyWhenABrandIsNamed() {
        var asked = 0
        PageClaims.impersonates("ร้านขนมบ้านเรา เข้าสู่ระบบ", "https://x-example.com/") { asked++; 1 }
        assertEquals(0, asked)
    }

    @Test fun botChecksAndTakenDownPages() {
        assertTrue(PageClaims.isBotCheck("รอสักครู่...")); assertTrue(PageClaims.isBotCheck("Just a moment..."))
        assertTrue(PageClaims.isBotCheck("One moment, please..."))
        assertFalse(PageClaims.isBotCheck("ข่าววันนี้"))
        assertTrue(PageClaims.isTakenDown("Suspected Phishing | Cloudflare"))
        assertFalse(PageClaims.isTakenDown("Suspected phishing: what to do"))
    }

    @Test fun theScanReportCarriesTheClaim() {
        val id = "095be615-a8ad-4c33-8e9c-c7612fbf6c9f"
        fun run(title: String, url: String) = UrlScanner("acc", "tok", object : UrlScanner.Http {
            override fun send(method: String, uri: java.net.URI, token: String, json: String?) = 200 to
                """{"task":{"uuid":"$id","success":true},"page":{"title":"$title","url":"$url"},"verdicts":{"overall":{"malicious":false}}}""".toByteArray()
        }).result(id)!!
        val fake = run("KBank เข้าสู่ระบบ", "https://abc.pages.dev/")
        assertEquals("ธนาคารกสิกรไทย", fake["impersonates"]!!.jsonPrimitive.content)
        assertEquals(listOf("ธนาคารกสิกรไทย"), fake["phishing"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("blocked", run("รอสักครู่...", "https://a-example.com/")["content"]!!.jsonPrimitive.content)
        assertEquals("true", run("Suspected Phishing | Cloudflare", "https://a.pages.dev/")["malicious"]!!.jsonPrimitive.content)
    }
}

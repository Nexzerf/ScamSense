package com.scamsense.checkapi

import com.scamsense.core.engine.CheckType
import org.junit.Assert.assertEquals
import org.junit.Test

/** Characterization of the original POST /check: what one box becomes (written before the URL split). */
class LegacyCheckTest {
    @Test fun aLoneLinkIsALink() {
        assertEquals(CheckType.LINK, detectType("https://example.org/a"))
        assertEquals(CheckType.LINK, detectType("bit.ly/3abcd"))
        assertEquals(CheckType.LINK, detectType("  www.example.com  "))
    }

    @Test fun aLoneNumberIsAPhone() {
        assertEquals(CheckType.PHONE, detectType("081-234-5678"))
        assertEquals(CheckType.PHONE, detectType("+66 81 234 5678"))
    }

    @Test fun anythingElseIsAMessage() {
        assertEquals(CheckType.MESSAGE, detectType(""))
        assertEquals(CheckType.MESSAGE, detectType("บัญชีของคุณถูกระงับ กดลิงก์ bit.ly/3abcd"))
        assertEquals(CheckType.MESSAGE, detectType("https://a.example https://b.example"))
        assertEquals(CheckType.MESSAGE, detectType("สวัสดี"))
    }
}

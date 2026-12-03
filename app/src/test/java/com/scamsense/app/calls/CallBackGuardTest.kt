package com.scamsense.app.calls

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.scamsense.app.data.AppSettings
import com.scamsense.app.data.withBlocked
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CallBackGuardTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test fun calledBackNumbersOnTheBlockListAreScam_inAnySpelling() {
        val blocked = listOf("02-123-4567")
        assertTrue(CallBackGuard.isScamNumber("021234567", blocked))
        assertTrue(CallBackGuard.isScamNumber("+6621234567", blocked))
        assertFalse(CallBackGuard.isScamNumber("0812345678", blocked))
    }

    @Test fun alwaysBlockedPrefixesAreScam_andEmptyNumbersAreNot() {
        assertTrue(CallBackGuard.isScamNumber("+697123456", emptyList()))
        assertFalse(CallBackGuard.isScamNumber("", emptyList()))
        assertFalse(CallBackGuard.isScamNumber("*#06#", emptyList()))
    }

    @Test fun officialNumbersAreNeverScam() {
        assertFalse(CallBackGuard.isScamNumber("1441", emptyList()))
    }

    @Test fun iAmSureLetsTheNumberThroughForAShortWhile() {
        val now = System.currentTimeMillis()
        assertFalse(CallBackGuard.isAllowed(app, "0899999999", now))
        CallBackGuard.allowOnce(app, "089-999-9999", now)
        assertTrue(CallBackGuard.isAllowed(app, "+66899999999", now + 60_000))
        assertFalse(CallBackGuard.isAllowed(app, "0899999999", now + CallBackGuard.ALLOW_MS + 1))
    }

    @Test fun autoBlockAddsNewNumbersOnce_andSkipsOfficialOnes() {
        val s = AppSettings(blockedNumbers = listOf("02-123-4567"))
            .withBlocked(listOf("021234567", "0899999999", "1441", "02-888-8888", "+66899999999"), com.scamsense.app.data.BlockSource.MESSAGE)
        assertEquals(listOf("02-123-4567", "0899999999"), s.blockedNumbers)
        assertTrue(CallBackGuard.isScamNumber("0899999999", s.blockedNumbers))
    }
}

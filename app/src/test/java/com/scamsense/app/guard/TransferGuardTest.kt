package com.scamsense.app.guard

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TransferGuardTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val t0 = 1_700_000_000_000L

    private fun window(dangerous: Boolean, source: RiskWindow.Source, at: Long = t0, len: Long = 30 * 60_000L, type: String? = null) =
        RiskWindow(at, at + len, "0812345678", dangerous, source, type)

    // ---------------------------------------------------------------- bank apps

    @Test fun knownThaiBankPackagesAreBankApps() {
        listOf("com.kasikorn.retail.mbanking.wap", "com.scb.phone", "ktbcs.netbank", "com.ktb.customer.qr",
            "com.bbl.mobilebanking", "com.krungsri.kma", "com.mobilife.gsb.mymo", "th.co.truemoney.wallet")
            .forEach { assertTrue(it, BankApps.isBankApp(it, null)) }
    }

    @Test fun bankAppsAreRecognisedByName() {
        listOf("K PLUS", "SCB EASY", "Krungthai NEXT", "ธนาคารออมสิน", "Bualuang mBanking", "ttb touch", "UOB TMRW",
            "CIMB THAI", "เป๋าตัง", "KKP Mobile", "New Bank App", "BAAC A-Mobile", "Trust Wallet")
            .forEach { assertTrue(it, BankApps.isBankApp("x.y.$it".replace(' ', '_'), it)) }
    }

    @Test fun ordinaryAppsAreNotBankApps() {
        listOf("LINE", "Facebook", "YouTube", "Power Bank Monitor", "Google Wallet", "Scbx Games", "Calculator", "Shopee", "", null)
            .forEach { assertFalse(it.toString(), BankApps.isBankApp("com.example.app", it)) }
    }

    // ---------------------------------------------------------------- window merging

    @Test fun confirmedScamIsNotDowngradedByALaterUnknownCall() {
        val scam = window(true, RiskWindow.Source.LIVE_CALL, type = "แอบอ้างตำรวจ")
        val unknown = window(false, RiskWindow.Source.UNKNOWN_CALL, at = t0 + 60_000, len = 20 * 60_000L)
        val m = RiskWindow.merge(scam, unknown, t0 + 60_000)
        assertTrue(m.dangerous)
        assertEquals(RiskWindow.Source.LIVE_CALL, m.source)
        assertEquals("แอบอ้างตำรวจ", m.scamType)
        assertEquals(t0, m.startedAt)
        assertEquals(t0 + 30 * 60_000L, m.until)
    }

    @Test fun unknownCallIsUpgradedWhenTheCallTurnsOutToBeAScam() {
        val unknown = window(false, RiskWindow.Source.UNKNOWN_CALL, len = 20 * 60_000L)
        val scam = window(true, RiskWindow.Source.LIVE_CALL, at = t0 + 120_000)
        val m = RiskWindow.merge(unknown, scam, t0 + 120_000)
        assertTrue(m.dangerous)
        assertEquals(t0, m.startedAt)
        assertEquals(t0 + 120_000 + 30 * 60_000L, m.until)
    }

    @Test fun anExpiredWindowIsReplaced() {
        val old = window(true, RiskWindow.Source.LIVE_CALL, len = 60_000)
        val new = window(false, RiskWindow.Source.UNKNOWN_CALL, at = t0 + 120_000)
        assertEquals(new, RiskWindow.merge(old, new, t0 + 120_000))
    }

    @Test fun mergeKeepsTheSentSmsFlag() {
        val old = window(true, RiskWindow.Source.LIVE_CALL).copy(smsSent = true)
        assertTrue(RiskWindow.merge(old, window(true, RiskWindow.Source.LIVE_CALL, at = t0 + 1_000), t0 + 1_000).smsSent)
    }

    // ---------------------------------------------------------------- when to warn

    @Test fun warnsOnlyInsideAnOpenWindow() {
        val w = window(true, RiskWindow.Source.LIVE_CALL)
        assertTrue(TransferGuardPolicy.shouldWarn(t0 + 1_000, w, 0, 0, null, "bank"))
        assertFalse(TransferGuardPolicy.shouldWarn(t0 + 31 * 60_000L, w, 0, 0, null, "bank"))
        assertFalse(TransferGuardPolicy.shouldWarn(t0 + 1_000, null, 0, 0, null, "bank"))
    }

    @Test fun snoozeAndReturningToTheSameAppDoNotRepeatTheWarning() {
        val w = window(true, RiskWindow.Source.LIVE_CALL)
        assertFalse(TransferGuardPolicy.shouldWarn(t0 + 5_000, w, snoozedUntil = t0 + 600_000, lastWarnAt = 0, lastWarnPackage = null, packageName = "bank"))
        assertFalse(TransferGuardPolicy.shouldWarn(t0 + 5_000, w, 0, lastWarnAt = t0, lastWarnPackage = "bank", packageName = "bank"))
        // Another bank app right away, or the same one later: warn again.
        assertTrue(TransferGuardPolicy.shouldWarn(t0 + 5_000, w, 0, lastWarnAt = t0, lastWarnPackage = "bank", packageName = "wallet"))
        assertTrue(TransferGuardPolicy.shouldWarn(t0 + 60_000, w, 0, lastWarnAt = t0, lastWarnPackage = "bank", packageName = "bank"))
    }

    @Test fun dangerousWarningsHoldTheContinueButtonLonger() {
        assertTrue(TransferGuardPolicy.holdSeconds(true) > TransferGuardPolicy.holdSeconds(false))
    }

    // ---------------------------------------------------------------- storage + message

    @Test fun windowIsStoredMergedAndClosed() {
        RiskWindows.close(app)
        val now = System.currentTimeMillis()
        assertNull(RiskWindows.current(app, now))
        RiskWindows.open(app, RiskWindow(now, now + 60_000, "0899999999", false, RiskWindow.Source.UNKNOWN_CALL), now)
        RiskWindows.open(app, RiskWindow(now, now + 120_000, "0899999999", true, RiskWindow.Source.LIVE_CALL, "หลอกลงทุน"), now)
        val w = assertNotNullAnd(RiskWindows.current(app, now))
        assertTrue(w.dangerous)
        assertEquals("หลอกลงทุน", w.scamType)
        assertEquals(now + 120_000, w.until)
        RiskWindows.close(app)
        assertNull(RiskWindows.current(app, now))
    }

    @Test fun caregiverMessageNamesTheAppAndTheCaller() {
        val m = TransferGuard.caregiverMessage("K PLUS", window(true, RiskWindow.Source.LIVE_CALL, type = "แอบอ้างตำรวจ"), t0)
        assertTrue(m, "K PLUS" in m && "0812345678" in m && "แอบอ้างตำรวจ" in m && "โทรหา" in m)
        assertFalse(m, "http" in m)
    }

    @Test fun statsCountEventsInARange() {
        ProtectionStats.clear(app)
        val now = System.currentTimeMillis()
        ProtectionStats.record(app, ProtectionStats.Event.TRANSFER_WARNING, now - 8L * 24 * 3600 * 1000)
        ProtectionStats.record(app, ProtectionStats.Event.TRANSFER_WARNING, now - 1_000)
        ProtectionStats.record(app, ProtectionStats.Event.SCAM_CALL, now - 2_000)
        val week = ProtectionStats.counts(app, now - 7L * 24 * 3600 * 1000)
        assertEquals(1, week[ProtectionStats.Event.TRANSFER_WARNING])
        assertEquals(1, week[ProtectionStats.Event.SCAM_CALL])
        assertNull(week[ProtectionStats.Event.RISKY_APP])
        assertEquals(2, ProtectionStats.total(week))
    }

    private fun <T> assertNotNullAnd(v: T?): T { assertNotNull(v); return v!! }
}

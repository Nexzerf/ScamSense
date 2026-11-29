package com.scamsense.app.guard

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.scamsense.app.ScamSenseApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WeeklySummaryTest {

    private val bkk = TimeZone.getTimeZone("Asia/Bangkok")
    private val from = 1_763_769_600_000L // 22 Nov 2025 07:00 Bangkok
    private val to = from + WeeklySummary.WEEK_MS

    @Test fun summaryListsWhatWasCaught() {
        val t = WeeklySummary.text(mapOf(
            ProtectionStats.Event.SCAM_CALL to 2, ProtectionStats.Event.HUNG_UP to 1, ProtectionStats.Event.DANGEROUS_MESSAGE to 3,
        ), from, to, bkk)
        assertTrue(t, t.startsWith("ScamSense สรุปสัปดาห์ (22 พ.ย.-29 พ.ย.):"))
        assertTrue(t, "สายมิจฉาชีพ 2, วางสายให้ 1, ข้อความอันตราย 3" in t)
        assertFalse(t, "http" in t)
    }

    @Test fun bankAppAfterAScamCallAsksTheCaregiverToCheck() {
        val t = WeeklySummary.text(mapOf(ProtectionStats.Event.TRANSFER_WARNING to 1), from, to, bkk)
        assertTrue(t, "ควรโทรถามว่าไม่ได้โอนเงิน" in t)
    }

    @Test fun quietWeekSaysProtectionStillRuns() {
        val t = WeeklySummary.text(emptyMap(), from, to, bkk)
        assertTrue(t, "ไม่พบสายหรือข้อความอันตราย" in t && "ทำงานปกติ" in t)
    }

    @Test fun dueAfterAWeekButNotOnTheFirstRun() {
        assertFalse(WeeklySummary.due(to, 0L))
        assertFalse(WeeklySummary.due(from + 3 * 86_400_000L, from))
        assertTrue(WeeklySummary.due(to, from))
        assertTrue(WeeklySummary.due(to - 60 * 60_000L, from)) // the twice-daily job may run a little early
    }

    @Test fun sendIfDueStartsTheClockThenSendsAWeekLater() {
        val app = ApplicationProvider.getApplicationContext<ScamSenseApplication>()
        shadowOf(app as Application).grantPermissions(Manifest.permission.SEND_SMS)
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        runBlocking { app.container.settingsRepository.ensureLoaded(); app.container.settingsRepository.update { it.copy(caregiverName = "สมใจ", caregiverPhone = "0812345678") } }
        app.getSharedPreferences("weekly_summary", Context.MODE_PRIVATE).edit().clear().commit()
        val sms = shadowOf(app.getSystemService(SmsManager::class.java))
        val now = System.currentTimeMillis()

        WeeklySummary.sendIfDue(app, now)
        assertNull("first run only starts the clock", sms.lastSentTextMessageParams)
        WeeklySummary.sendIfDue(app, now + 86_400_000L)
        assertNull(sms.lastSentTextMessageParams)

        // A week later the SMS goes out (the radio never confirms in Robolectric: short timeout).
        val t = Thread { WeeklySummary.sendIfDue(app, now + WeeklySummary.WEEK_MS) }
        t.start()
        val end = System.currentTimeMillis() + 5_000
        while (sms.lastSentTextMessageParams == null && sms.lastSentMultipartTextMessageParams == null && System.currentTimeMillis() < end) Thread.sleep(20)
        val to = sms.lastSentTextMessageParams?.destinationAddress ?: sms.lastSentMultipartTextMessageParams?.destinationAddress
        assertEquals("0812345678", to)
        t.interrupt()
    }
}

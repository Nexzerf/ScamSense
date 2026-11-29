package com.scamsense.app.livecall

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.os.Looper
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The caregiver SMS counts as sent only when the radio confirms it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CaregiverSmsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    }

    private fun sendAndAnswer(resultCode: Int?): CaregiverAlert.SmsResult {
        var result: CaregiverAlert.SmsResult? = null
        var err: Throwable? = null
        val t = Thread { try { result = CaregiverAlert.sendSmsConfirmed(app, "081-234-5678", "ทดสอบ", timeoutMs = 3_000) } catch (e: Throwable) { err = e } }
        t.start()
        val sms = shadowOf(app.getSystemService(SmsManager::class.java))
        var params = sms.lastSentTextMessageParams
        val end = System.currentTimeMillis() + 3_000
        while (params == null && System.currentTimeMillis() < end) { Thread.sleep(20); params = sms.lastSentTextMessageParams }
        if (params == null) { t.join(5_000); throw AssertionError("SMS was not handed to the radio; result=$result err=$err ${err?.stackTrace?.take(4)}") }
        assertEquals("0812345678", params!!.destinationAddress)
        if (resultCode != null) params.sentIntent.send(app, resultCode, null)
        while (t.isAlive) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        return result!!
    }

    @Test fun sentWhenTheRadioConfirms() {
        assertEquals(CaregiverAlert.SmsOutcome.SENT, sendAndAnswer(Activity.RESULT_OK).outcome)
    }

    @Test fun failedWhenTheRadioRefuses() {
        val r = sendAndAnswer(SmsManager.RESULT_ERROR_NO_SERVICE)
        assertEquals(CaregiverAlert.SmsOutcome.FAILED, r.outcome)
        assertEquals("ไม่มีสัญญาณ", r.detail)
    }

    @Test fun timeoutWhenNothingComesBack() {
        assertEquals(CaregiverAlert.SmsOutcome.TIMEOUT, sendAndAnswer(null).outcome)
    }

    @Test fun noPermissionIsReported() {
        shadowOf(app).denyPermissions(Manifest.permission.SEND_SMS)
        assertEquals(CaregiverAlert.SmsOutcome.NO_PERMISSION, CaregiverAlert.sendSmsConfirmed(app, "0812345678", "x").outcome)
    }
}

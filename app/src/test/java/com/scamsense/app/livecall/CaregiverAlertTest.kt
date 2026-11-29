package com.scamsense.app.livecall

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CaregiverAlertTest {

    private val at = Calendar.getInstance().apply { set(2026, 10, 29, 14, 32) }.timeInMillis

    @Test fun messageNamesCallerTypeAndTime() {
        val m = CaregiverAlert.message("+66 2 123 4567", "แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ", at, autoHangUp = true)
        assertTrue(m.startsWith("ScamSense แจ้งเตือน"))
        assertTrue("+66 2 123 4567" in m)
        assertTrue("(แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ)" in m)
        assertTrue("14:32" in m)
        assertTrue("วางสายให้แล้ว" in m)
        assertFalse("http" in m) // never a link in an alert
    }

    @Test fun messageWithoutNumberOrType() {
        val m = CaregiverAlert.message("", null, at, autoHangUp = false)
        assertTrue("เบอร์ที่ไม่รู้จัก" in m)
        assertFalse("()" in m)
        assertTrue("เตือนให้วางสายแล้ว" in m)
    }

    @Test fun emailValidation() {
        assertTrue(CaregiverAlert.isValidEmail("somjai@gmail.com"))
        assertTrue(CaregiverAlert.isValidEmail(" a.b+c@mail.co.th "))
        assertFalse(CaregiverAlert.isValidEmail("somjai@"))
        assertFalse(CaregiverAlert.isValidEmail("somjai gmail.com"))
        assertFalse(CaregiverAlert.isValidEmail(""))
    }
}

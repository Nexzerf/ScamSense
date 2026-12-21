package com.scamsense.app.guard

import android.app.Notification
import android.os.Bundle
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.data.withBlockedSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MessageGuardTest {

    /** No network in tests: the link checker answers nothing unless a test says otherwise. */
    @org.junit.Before fun offline() { MessageCheck.online = { _, _ -> null } }

    // ---------------------------------------------------------------- pure helpers

    @Test fun onlyMessagingAppsAreWatched() {
        assertEquals("LINE", MessageText.appName("jp.naver.line.android", null))
        assertEquals("ข้อความ", MessageText.appName("com.google.android.apps.messaging", null))
        assertEquals("ข้อความ", MessageText.appName("com.vendor.sms", "com.vendor.sms"))
        assertNull(MessageText.appName("com.google.android.youtube", "com.vendor.sms"))
    }

    @Test fun picksTheNewestMessage() {
        assertEquals("ล่าสุด: บัญชีของท่านถูกระงับ", MessageText.pick("2 ข้อความใหม่", null,
            listOf("สวัสดีครับคุณยาย วันนี้", "ล่าสุด: บัญชีของท่านถูกระงับ")))
        assertEquals("ข้อความเต็มยาวกว่าเดิมมาก", MessageText.pick("ข้อความสั้นตัด…", "ข้อความเต็มยาวกว่าเดิมมาก", emptyList()))
    }

    @Test fun placeholdersAndShortTextAreSkipped() {
        assertNull(MessageText.pick("รูปภาพ", null, emptyList()))
        assertNull(MessageText.pick("3 new messages", null, emptyList()))
        assertNull(MessageText.pick("โอเคจ้า", null, emptyList()))
        assertNull(MessageText.pick(null, null, emptyList()))
    }

    @Test fun sameMessageCountsOnceInTenMinutes() {
        val d = MessageText.Dedupe()
        assertTrue(d.firstTime("line", "hello there friend", 0))
        assertFalse(d.firstTime("line", "hello there friend", 60_000))
        assertTrue(d.firstTime("sms", "hello there friend", 60_000))
        assertTrue(d.firstTime("line", "hello there friend", 11 * 60_000L))
    }

    // ---------------------------------------------------------------- the listener end to end

    @Test fun scamSmsNotificationIsCheckedAndSavedToHistory() {
        val app = ApplicationProvider.getApplicationContext<ScamSenseApplication>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val service = Robolectric.setupService(MessageWatchService::class.java)
        val text = "แจ้งเตือน! บัญชีของท่านถูกระงับ กรุณายืนยันตัวตนภายใน 24 ชม. ที่ http://kbank-verify.xyz/login พร้อมกรอกรหัส OTP"
        val n = NotificationCompat.Builder(app, "x")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("KBank")
            .setContentText(text)
            .build()
        @Suppress("DEPRECATION")
        val sbn = StatusBarNotification("com.google.android.apps.messaging", "com.google.android.apps.messaging", 1, null,
            Process.myUid(), 0, 0, n, Process.myUserHandle(), System.currentTimeMillis())
        service.onNotificationPosted(sbn)
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(30_000) { service.lastCheck?.join() } }
        val history = app.container.historyRepository.items
        val saved = history.value.firstOrNull { it.summary.startsWith("ข้อความจาก ข้อความ · KBank") }
        assertTrue("not saved: ${history.value.map { it.summary }}", saved != null)
        assertEquals(com.scamsense.core.engine.RiskLevel.DANGEROUS, saved!!.level)
        // Its link is remembered, so link checking stops it whatever it looks like.
        val flagged = FlaggedLinks.find(app, "https://kbank-verify.xyz/login")
        assertTrue("flagged: $flagged urls=${saved.extractedUrls}", flagged != null && flagged.dangerous)
        // Strict mode: no "draw over apps" here, so the warning notification carries a full-screen intent.
        val nm = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        val warning = nm.allNotifications.firstOrNull { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.startsWith("อันตราย!") == true }
        assertTrue("notifications: ${nm.allNotifications.map { it.extras.getCharSequence(Notification.EXTRA_TITLE) }}", warning != null && warning.fullScreenIntent != null)
    }

    @Test fun ordinaryChatIsNotSaved() {
        val app = ApplicationProvider.getApplicationContext<ScamSenseApplication>()
        val service = Robolectric.setupService(MessageWatchService::class.java)
        val extras = Bundle()
        val n = Notification.Builder(app).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("ลูกสาว").setContentText("แม่จ๋า เย็นนี้หนูจะแวะไปกินข้าวที่บ้านนะ").setExtras(extras).build()
        @Suppress("DEPRECATION")
        val sbn = StatusBarNotification("jp.naver.line.android", "jp.naver.line.android", 2, null,
            Process.myUid(), 0, 0, n, Process.myUserHandle(), System.currentTimeMillis())
        service.onNotificationPosted(sbn)
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(30_000) { service.lastCheck?.join() } }
        assertTrue(app.container.historyRepository.items.value.none { it.summary.contains("ลูกสาว") })
    }

    @Test fun blockedSenderIsHiddenWithoutBeingChecked() {
        val app = ApplicationProvider.getApplicationContext<ScamSenseApplication>()
        val repo = app.container.settingsRepository
        kotlinx.coroutines.runBlocking {
            repo.ensureLoaded()
            repo.update { it.withBlockedSender("ข้อความ", "TH-POST") }
        }
        val service = Robolectric.setupService(MessageWatchService::class.java)
        val text = "พัสดุของท่านตกค้าง กรุณาชำระค่าธรรมเนียมที่ http://thpost-th.top/pay ภายในวันนี้"
        val n = NotificationCompat.Builder(app, "x").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("TH-POST").setContentText(text).build()
        @Suppress("DEPRECATION")
        val sbn = StatusBarNotification("com.google.android.apps.messaging", "com.google.android.apps.messaging", 3, null,
            Process.myUid(), 0, 0, n, Process.myUserHandle(), System.currentTimeMillis())
        service.onNotificationPosted(sbn)
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(30_000) { service.lastCheck?.join() } }
        assertEquals(1, repo.settings.value.blockedSenders.single().hidden)
        assertTrue(app.container.historyRepository.items.value.none { it.summary.contains("TH-POST") })
        // The same notification posted again (an update) is hidden again but counted once.
        service.onNotificationPosted(sbn)
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(30_000) { service.lastCheck?.join() } }
        assertEquals(1, repo.settings.value.blockedSenders.single().hidden)
    }
}

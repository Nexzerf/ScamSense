package com.scamsense.app.guard

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.scamsense.app.ScamSenseApplication
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ChatGuardTest {

    @Before fun offline() { MessageCheck.online = { _, _ -> null } }

    // ---------------------------------------------------------------- chat apps

    @Test fun moreChatAppsAreWatched() {
        assertEquals("Telegram", MessageText.appName("org.telegram.messenger", null))
        assertEquals("Viber", MessageText.appName("com.viber.voip", null))
        assertEquals("Facebook", MessageText.appName("com.facebook.katana", null))
        assertEquals("Instagram", MessageText.appName("com.instagram.android", null))
        // Screens are read for chat apps only: not SMS, mail or feeds.
        assertTrue("jp.naver.line.android" in MessageText.CHAT_APPS)
        assertTrue("com.facebook.orca" in MessageText.CHAT_APPS)
        assertFalse("com.facebook.katana" in MessageText.CHAT_APPS)
        assertFalse("com.google.android.apps.messaging" in MessageText.CHAT_APPS)
        assertFalse("com.google.android.gm" in MessageText.CHAT_APPS)
    }

    @Test fun theServiceConfigListsTheSameApps() {
        val xml = listOf("src/main/res/xml/chat_screen_service.xml", "app/src/main/res/xml/chat_screen_service.xml")
            .map(::File).first { it.exists() }.readText()
        val listed = Regex("packageNames=\"([^\"]+)\"").find(xml)!!.groupValues[1].split(',').toSet()
        assertEquals(MessageText.CHAT_APPS, listed)
    }

    // ---------------------------------------------------------------- reading a chat screen

    @Test fun messagesOnAChatScreen() {
        val n = { t: String?, d: String?, e: Boolean -> ChatScreenText.Node(t, d, e) }
        val got = ChatScreenText.messages(listOf(
            n("คุณป้าสมศรี", null, false),                                           // chat title: short
            n("สวัสดีค่ะ ดิฉันเป็นเจ้าหน้าที่จากธนาคาร ขอแจ้งว่าบัญชีของท่านถูกระงับ", null, false),
            n("14:32", null, false), n("อ่านแล้ว", null, false),
            n(null, "กรุณากดลิงก์ https://kbank-th.top/verify เพื่อยืนยันตัวตนภายในวันนี้", false), // only a description
            n("พิมพ์ข้อความยาวที่ผู้ใช้กำลังพิมพ์อยู่ในช่อง", null, true),                     // being typed
            n("สวัสดีค่ะ ดิฉันเป็นเจ้าหน้าที่จากธนาคาร ขอแจ้งว่าบัญชีของท่านถูกระงับ", null, false), // same bubble twice
        ))
        assertEquals(listOf(
            "สวัสดีค่ะ ดิฉันเป็นเจ้าหน้าที่จากธนาคาร ขอแจ้งว่าบัญชีของท่านถูกระงับ",
            "กรุณากดลิงก์ https://kbank-th.top/verify เพื่อยืนยันตัวตนภายในวันนี้",
        ), got)
    }

    @Test fun eachTextOnceAndAFewAMinute() {
        val seen = ChatScreenText.Seen(max = 2)
        assertFalse(seen.has("LINE", "a")); seen.add("LINE", "a")
        assertTrue(seen.has("LINE", "a")); assertFalse(seen.has("Telegram", "a"))
        seen.add("LINE", "b"); seen.add("LINE", "c")
        assertFalse(seen.has("LINE", "a"))
        val rate = ChatScreenText.Rate(perMinute = 2)
        assertTrue(rate.allow(0)); assertTrue(rate.allow(1)); assertFalse(rate.allow(2)); assertTrue(rate.allow(60_001))
    }

    @Test fun turningItOnKeepsOtherAccessibilityServices() {
        assertEquals("a/.X", ChatScreenText.withService("null", "a/.X"))
        assertEquals("a/.X", ChatScreenText.withService("", "a/.X"))
        assertEquals("b/.Y:a/.X", ChatScreenText.withService("b/.Y", "a/.X"))
        assertEquals("a/.X:b/.Y", ChatScreenText.withService("a/.X:b/.Y", "a/.X"))
    }

    // ---------------------------------------------------------------- online link check

    @Test fun onlyTheLinkIsSentCutBeforeTheQuery() {
        assertEquals("https://kbank-th.top/verify", OnlineLinkCheck.shareable("https://KBank-TH.top/verify?id=0812345678#x"))
        assertEquals("https://bit.ly/abc", OnlineLinkCheck.shareable("bit.ly/abc"))
        assertEquals("http://x.example:8080/", OnlineLinkCheck.shareable("http://x.example:8080"))
        assertNull(OnlineLinkCheck.shareable("mailto:a@b.c"))
        assertNull(OnlineLinkCheck.shareable("https://localhost/"))
    }

    @Test fun theServersAnswerIsRead() {
        val a = OnlineLinkCheck.parse("""{"verdict":"dangerous","evidence":[
            {"source":"feed","kind":"risk","code":"feed_phishing","title":"ลิงก์นี้อยู่ในรายการเว็บหลอกลวง","detail":"..."},
            {"source":"registry","kind":"info","code":"domain_age","title":"โดเมนจดทะเบียนมาแล้ว 3 ปี","detail":"..."}]}""")!!
        assertTrue(a.dangerous)
        assertEquals(listOf("ลิงก์นี้อยู่ในรายการเว็บหลอกลวง"), a.reasons)
        assertNull(OnlineLinkCheck.parse("<html>"))
    }

    private fun result(level: RiskLevel) = RiskResult(CheckType.MESSAGE, 10, level, false, "s", emptyList(), emptyList(), null,
        "p", listOf("https://x.example/a"), emptyList(), 0, 0)

    @Test fun aListedLinkMakesTheMessageDangerous() {
        val bad = OnlineLinkCheck.Answer("dangerous", listOf("ลิงก์นี้อยู่ในรายการเว็บหลอกลวง"))
        val r = MessageCheck.escalate(result(RiskLevel.SAFE), listOf(bad))
        assertEquals(RiskLevel.DANGEROUS, r.level)
        assertTrue(r.shouldBlock)
        assertEquals("ลิงก์นี้อยู่ในรายการเว็บหลอกลวง", r.signals.first().title)
        assertEquals(RiskLevel.SUSPICIOUS, MessageCheck.escalate(result(RiskLevel.SAFE), listOf(OnlineLinkCheck.Answer("suspicious", emptyList()))).level)
        assertEquals(RiskLevel.SAFE, MessageCheck.escalate(result(RiskLevel.SAFE), listOf(OnlineLinkCheck.Answer("no_known_risk", emptyList()))).level)
    }

    @Test fun aChatMessageWithAListedLinkIsWarnedAbout() {
        val app = ApplicationProvider.getApplicationContext<ScamSenseApplication>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val asked = ArrayList<String>()
        MessageCheck.online = { u, _ -> asked += u; OnlineLinkCheck.Answer("dangerous", listOf("ลิงก์นี้อยู่ในรายการเว็บหลอกลวง")) }
        val service = Robolectric.setupService(MessageWatchService::class.java)
        // Reads as an ordinary chat: only the link checker knows the site.
        val text = "ดูรูปงานเลี้ยงเมื่อวานได้ที่นี่นะคะ https://photo-share-th.example/album/2024"
        val n = NotificationCompat.Builder(app, "x").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("น้องเมย์").setContentText(text).build()
        @Suppress("DEPRECATION")
        val sbn = StatusBarNotification("org.telegram.messenger", "org.telegram.messenger", 9, null,
            Process.myUid(), 0, 0, n, Process.myUserHandle(), System.currentTimeMillis())
        service.onNotificationPosted(sbn)
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(30_000) { service.lastCheck?.join() } }
        assertTrue("asked: $asked", asked.any { "photo-share-th.example" in it })
        val saved = app.container.historyRepository.items.value.firstOrNull { it.summary.startsWith("ข้อความจาก Telegram · น้องเมย์") }
        assertTrue(saved != null && saved.level == RiskLevel.DANGEROUS)
        val nm = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        assertTrue(nm.allNotifications.any { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.startsWith("อันตราย!") == true })
    }

    @Test fun theStepsNameLineAndTelegram() {
        val s = com.scamsense.app.ui.screens.IN_APP_BROWSER_STEPS
        assertTrue("LINE Labs" in s && "Telegram" in s && "Messenger" in s)
    }
}

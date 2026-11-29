package com.scamsense.app.livecall

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tells the caregiver straight away when a scam call is caught, so a family member can
 * call the older person back before any money moves.
 *
 * SMS goes out automatically (the user turns this on and grants SEND_SMS in Settings).
 * Email cannot be sent silently without a mail server, so it opens the mail app filled in.
 */
object CaregiverAlert {

    /** The SMS / email body. Plain Thai, no links (a link in an alert is itself a scam pattern). */
    fun message(caller: String, scamType: String?, atMillis: Long, autoHangUp: Boolean): String {
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(atMillis))
        val who = caller.ifBlank { "เบอร์ที่ไม่รู้จัก" }
        val kind = scamType?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val action = if (autoHangUp) "เตือนและวางสายให้แล้ว" else "เตือนให้วางสายแล้ว"
        return "ScamSense แจ้งเตือน: เครื่องนี้เพิ่งได้รับสายที่เข้าข่ายมิจฉาชีพ$kind จากเบอร์ $who เวลา $time น. " +
            "ระบบ$action กรุณาโทรหาเจ้าของเครื่องโดยเร็ว ว่ายังไม่ได้โอนเงินหรือบอกรหัสใด ๆ"
    }

    const val EMAIL_SUBJECT = "ScamSense: พบสายมิจฉาชีพโทรเข้าเครื่องผู้สูงอายุ"

    fun hasSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    enum class SmsOutcome { SENT, FAILED, NO_PERMISSION, BAD_NUMBER, TIMEOUT }

    /** Result of a send, confirmed by the radio (not just "the call did not throw"). */
    data class SmsResult(val outcome: SmsOutcome, val detail: String = "") {
        val sent get() = outcome == SmsOutcome.SENT

        /** For the user, in Thai. */
        fun message(name: String): String = when (outcome) {
            SmsOutcome.SENT -> "ส่งข้อความถึง $name แล้ว"
            SmsOutcome.NO_PERMISSION -> "ยังไม่ได้อนุญาตให้ ScamSense ส่ง SMS"
            SmsOutcome.BAD_NUMBER -> "เบอร์ผู้ดูแลไม่ถูกต้อง"
            SmsOutcome.TIMEOUT -> "ส่งข้อความไม่ทันเวลา (สัญญาณหรือซิมอาจมีปัญหา)"
            SmsOutcome.FAILED -> "ส่งข้อความไม่สำเร็จ ($detail)"
        }
    }

    /** Sends [text] to [phone]; true only when the radio confirmed every part was sent. Blocking. */
    fun sendSms(context: Context, phone: String, text: String): Boolean = sendSmsConfirmed(context, phone, text).sent

    /**
     * Sends an SMS and waits (up to [timeoutMs]) for the radio's "sent" result for every part.
     * Picks the default SMS SIM, or the first active SIM when the phone asks every time
     * (dual-SIM phones), so a background send does not fail silently. Call off the main thread.
     */
    fun sendSmsConfirmed(context: Context, phone: String, text: String, timeoutMs: Long = 30_000): SmsResult {
        val app = context.applicationContext
        val to = phone.filter { it.isDigit() || it == '+' }
        if (to.length < 9) return SmsResult(SmsOutcome.BAD_NUMBER)
        if (!hasSmsPermission(app)) return SmsResult(SmsOutcome.NO_PERMISSION)
        val sms = runCatching { smsManager(app) }.getOrElse { return SmsResult(SmsOutcome.FAILED, "ไม่พบซิม") }
        // divideMessage asks the SMS service and can throw; Thai text is UCS-2 anyway
        // (70 characters in one SMS, 67 per part when split).
        val parts = runCatching { sms.divideMessage(text) }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: ArrayList(if (text.length <= 70) listOf(text) else text.chunked(67))
        val action = app.packageName + ".SMS_SENT." + java.util.UUID.randomUUID()
        val latch = java.util.concurrent.CountDownLatch(parts.size)
        val errors = java.util.Collections.synchronizedList(ArrayList<Int>())
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (resultCode != android.app.Activity.RESULT_OK) errors += resultCode
                latch.countDown()
            }
        }
        return try {
            ContextCompat.registerReceiver(app, receiver, android.content.IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            val sent = ArrayList(parts.indices.map { k ->
                android.app.PendingIntent.getBroadcast(app, k, Intent(action).setPackage(app.packageName),
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_ONE_SHOT)
            })
            if (parts.size <= 1) sms.sendTextMessage(to, null, text, sent[0], null)
            else sms.sendMultipartTextMessage(to, null, parts, sent, null)
            when {
                !latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) -> SmsResult(SmsOutcome.TIMEOUT)
                errors.isEmpty() -> SmsResult(SmsOutcome.SENT)
                else -> SmsResult(SmsOutcome.FAILED, errorName(errors.first()))
            }
        } catch (e: Exception) {
            SmsResult(SmsOutcome.FAILED, e.javaClass.simpleName)
        } finally {
            runCatching { app.unregisterReceiver(receiver) }
        }
    }

    private fun errorName(code: Int) = when (code) {
        SmsManager.RESULT_ERROR_RADIO_OFF -> "ปิดสัญญาณโทรศัพท์อยู่"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "ไม่มีสัญญาณ"
        SmsManager.RESULT_ERROR_NULL_PDU, SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "เครือข่ายปฏิเสธ รหัส $code"
        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "ส่งถี่เกินไป"
        else -> "รหัส $code"
    }

    /** The default SMS SIM, else the first active SIM ("ask every time" on dual-SIM phones). */
    @android.annotation.SuppressLint("MissingPermission") // READ_PHONE_STATE is checked; failure falls back
    @Suppress("DEPRECATION")
    private fun smsManager(context: Context): SmsManager {
        val base: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
        fun forSub(id: Int): SmsManager =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) base.createForSubscriptionId(id) else SmsManager.getSmsManagerForSubscriptionId(id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val def = android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId()
            if (def != android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID) return forSub(def)
        }
        val canRead = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val first = if (!canRead) null else runCatching {
            context.getSystemService(android.telephony.SubscriptionManager::class.java)?.activeSubscriptionInfoList?.firstOrNull()?.subscriptionId
        }.getOrNull()
        return first?.let(::forSub) ?: base
    }

    /** What the test button sends. */
    const val TEST_MESSAGE = "ScamSense: ทดสอบการแจ้งเตือน ถ้าได้รับข้อความนี้ แปลว่าเมื่อมีสายมิจฉาชีพโทรเข้าเครื่องนี้ ระบบจะส่งข้อความแจ้งคุณอัตโนมัติ"

    fun isValidEmail(email: String): Boolean =
        Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(email.trim())

    /** Opens the user's mail app with the alert filled in; they press send. */
    fun emailIntent(email: String, body: String): Intent =
        Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(email.trim()))
            .putExtra(Intent.EXTRA_SUBJECT, EMAIL_SUBJECT)
            .putExtra(Intent.EXTRA_TEXT, body)
}

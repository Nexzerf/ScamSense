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

    /** Sends [text] to [phone]; false if not allowed or the radio refused it. */
    fun sendSms(context: Context, phone: String, text: String): Boolean {
        val to = phone.filter { it.isDigit() || it == '+' }
        if (to.length < 9 || !hasSmsPermission(context)) return false
        return runCatching {
            @Suppress("DEPRECATION")
            val sms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.getSystemService(SmsManager::class.java)
            else SmsManager.getDefault()
            val parts = sms.divideMessage(text)
            if (parts.size <= 1) sms.sendTextMessage(to, null, text, null, null)
            else sms.sendMultipartTextMessage(to, null, parts, null, null)
            true
        }.getOrDefault(false)
    }

    fun isValidEmail(email: String): Boolean =
        Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(email.trim())

    /** Opens the user's mail app with the alert filled in; they press send. */
    fun emailIntent(email: String, body: String): Intent =
        Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(email.trim()))
            .putExtra(Intent.EXTRA_SUBJECT, EMAIL_SUBJECT)
            .putExtra(Intent.EXTRA_TEXT, body)
}

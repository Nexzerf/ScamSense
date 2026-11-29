package com.scamsense.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.TextNormalizer

/**
 * Every outbound action opens the user's own app with the content pre-filled, so the
 * user always sees and confirms what is sent, and ScamSense needs no SMS/CALL permission.
 */
object Intents {

    const val AOC_HOTLINE = "1441"

    fun dial(context: Context, number: String): Boolean {
        val clean = number.filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return false
        return start(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", clean, null)))
    }

    /** Opens the dialer with a GSM/MMI code (e.g. call forwarding); the user presses call. */
    fun dialCode(context: Context, code: String): Boolean {
        if (code.isEmpty() || code.any { !(it.isDigit() || it in "*#+") }) return false
        return start(context, Intent(Intent.ACTION_DIAL, ("tel:" + Uri.encode(code)).toUri()))
    }

    /** Opens a web page (police online report) in the user's browser. */
    fun openUrl(context: Context, url: String): Boolean = start(context, Intent(Intent.ACTION_VIEW, url.toUri()))

    fun smsCaregiver(context: Context, phone: String, body: String): Boolean {
        val clean = phone.filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return false
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", clean, null))
            .putExtra("sms_body", body)
        return start(context, intent)
    }

    /**
     * Opens the first settings screen this phone has, falling back to the main Settings app.
     * Some OEM builds (ColorOS, MIUI) lack a few of the standard screens, so a tap on a
     * "open settings" button must never silently do nothing. Shows a short message when even
     * Settings cannot open.
     */
    fun openSettings(context: Context, vararg intents: Intent): Boolean {
        val chain = intents.toList() + Intent(android.provider.Settings.ACTION_SETTINGS)
        val ok = chain.any { start(context, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        if (!ok) android.widget.Toast.makeText(context, "เปิดการตั้งค่าไม่ได้ กรุณาเปิดแอปตั้งค่าเอง", android.widget.Toast.LENGTH_LONG).show()
        return ok
    }

    fun openSettings(context: Context, vararg actions: String): Boolean =
        openSettings(context, *actions.map { Intent(it) }.toTypedArray())

    fun shareText(context: Context, text: String, title: String = "ส่งต่อผลการตรวจ"): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        return start(context, Intent.createChooser(send, title))
    }

    /** Human-readable report for family members. Digits in the message are masked. */
    fun buildReport(result: RiskResult, caregiverName: String? = null): String = buildString {
        val greet = caregiverName?.takeIf { it.isNotBlank() }?.let { "ถึง $it: " } ?: ""
        append(greet)
        append(
            when {
                result.shouldBlock -> "⚠️ ScamSense เตือน: อันตราย ควรบล็อก"
                result.level == RiskLevel.DANGEROUS -> "⚠️ ScamSense เตือน: อันตราย"
                result.level == RiskLevel.SUSPICIOUS -> "⚠️ ScamSense เตือน: น่าสงสัย"
                else -> "ScamSense: ความเสี่ยงต่ำ"
            },
        )
        append(" (คะแนนเสี่ยง ${result.score}/100)\n")
        result.matchedScamType?.let { append("ลักษณะ: $it\n") }
        val reasons = result.signals.filter { it.weight > 0 }.take(3)
        if (reasons.isNotEmpty()) {
            append("เหตุผล:\n")
            reasons.forEach { append("• ${it.title}\n") }
        }
        if (result.inputPreview.isNotBlank()) {
            append("ข้อความที่ตรวจ: \"${TextNormalizer.preview(result.inputPreview, 160)}\"\n")
        }
        append("ช่วยดูให้หน่อยนะ ก่อนจะทำอะไรต่อ")
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    /** Extracts text another app shared with us (SEND / PROCESS_TEXT). Untrusted → sanitized. */
    fun extractSharedText(intent: Intent?): CharSequence? {
        if (intent == null) return null
        return try {
            when (intent.action) {
                Intent.ACTION_SEND -> if (intent.type?.startsWith("text/") == true) {
                    intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                } else null
                Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
                else -> null
            }
        } catch (_: RuntimeException) {
            // Malformed extras (BadParcelableException etc.) from a hostile sender.
            null
        }
    }
}

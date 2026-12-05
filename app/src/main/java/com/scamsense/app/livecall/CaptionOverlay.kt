package com.scamsense.app.livecall

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.live.CallCaption

/**
 * A small floating card over the call screen that shows what the other side is saying, as
 * the on-device recogniser hears it, with the risky words marked. Needs "display over other
 * apps" (already part of the live-call setup). The text is kept in memory for this call only.
 *
 * Every method may be called from any thread; the view is only touched on the main thread.
 * The card steps aside while the full-screen scam warning is on screen, and the user can
 * shrink it, drag it up or down, or close it for the rest of the call.
 */
class CaptionOverlay(context: Context) {

    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val wm = this.context.getSystemService(WindowManager::class.java)
    private val caption = CallCaption()

    private var root: LinearLayout? = null
    private var title: TextView? = null
    private var body: TextView? = null
    private var toggle: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var level = RiskLevel.SAFE
    private var collapsed = false
    private var closed = false
    /** The user pressed "ปิด" on this call; the notification then offers to bring the card back. */
    @Volatile var closedByUser = false
        private set
    /** Called on the main thread after the user closes the card. */
    var onUserClosed: (() -> Unit)? = null
    private var alertOnScreen = false

    fun line(text: String) = main.post { caption.onLine(text); render() }

    fun partial(text: String) = main.post { caption.onPartial(text); render() }

    /** Only goes up during a call, like the warnings. */
    fun level(l: RiskLevel) = main.post { if (l.ordinal > level.ordinal) { level = l; render() } }

    fun alertOnScreen(showing: Boolean) = main.post { alertOnScreen = showing; render() }

    fun remove() = main.post { closed = true; detach() }

    /** Brings back a card the user closed during this call (from the notification). */
    fun reopen() = main.post {
        if (closedByUser) { closedByUser = false; closed = false; collapsed = false; render() }
    }

    // ------------------------------------------------------------------ view

    private fun render() {
        if (closed || caption.isEmpty) return
        val r = root ?: attach() ?: return
        r.visibility = if (alertOnScreen) View.GONE else View.VISIBLE
        (r.background as? GradientDrawable)?.setStroke(dp(3), levelColor())
        title?.text = when (level) {
            RiskLevel.DANGEROUS -> "อันตราย · คำพูดปลายสาย"
            RiskLevel.SUSPICIOUS -> "น่าสงสัย · คำพูดปลายสาย"
            RiskLevel.SAFE -> "คำพูดปลายสาย (ถอดจากเสียง อาจผิดบ้าง)"
        }
        title?.setTextColor(if (level == RiskLevel.SAFE) MUTED else levelColor())
        toggle?.text = if (collapsed) "ขยาย" else "ย่อ"
        body?.visibility = if (collapsed) View.GONE else View.VISIBLE
        body?.text = styled()
    }

    private fun styled(): CharSequence {
        val sb = SpannableStringBuilder()
        fun add(text: String, color: Int) {
            if (sb.isNotEmpty()) sb.append('\n')
            val start = sb.length
            sb.append(text)
            sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            for (r in CallCaption.riskyRanges(text)) {
                sb.setSpan(ForegroundColorSpan(RISKY), start + r.first, start + r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), start + r.first, start + r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        caption.shown.forEach { add(it, TEXT) }
        if (caption.partial.isNotEmpty()) add(caption.partial, PARTIAL)
        return sb
    }

    private fun attach(): LinearLayout? {
        if (!ScamAlert.canShowOnTop(context) || wm == null) return null
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val t = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(6), dp(8), dp(6))
        }
        head.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val small = button("ย่อ") { collapsed = !collapsed; render() }
        head.addView(small)
        head.addView(button("ปิด") { closed = true; closedByUser = true; detach(); onUserClosed?.invoke() })
        val b = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(TEXT)
            setLineSpacing(0f, 1.15f)
            setPadding(0, dp(2), 0, dp(4))
        }
        val r = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(6), dp(8), dp(10))
            background = GradientDrawable().apply {
                setColor(CARD)
                cornerRadius = dp(16).toFloat()
                setStroke(dp(3), levelColor())
            }
            addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val p = WindowManager.LayoutParams(
            context.resources.displayMetrics.widthPixels - dp(24),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Never takes the keyboard or touches outside the card: the call screen keeps working.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(TOP_DP)
        }
        dragBy(t, r, p)
        val ok = runCatching { wm.addView(r, p); true }.getOrDefault(false)
        if (!ok) { closed = true; return null } // permission withdrawn mid-call: stay out of the way
        root = r; title = t; body = b; toggle = small; params = p
        return r
    }

    private fun button(label: String, onClick: () -> Unit) = TextView(context).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(TEXT)
        minWidth = dp(48); minHeight = dp(40)
        gravity = Gravity.CENTER
        setPadding(dp(10), 0, dp(10), 0)
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** Dragging the title moves the card up or down (away from the caller's name or the keypad). */
    @SuppressLint("ClickableViewAccessibility")
    private fun dragBy(handle: View, card: View, p: WindowManager.LayoutParams) {
        var startY = 0f
        var startPos = 0
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = e.rawY; startPos = p.y; true }
                MotionEvent.ACTION_MOVE -> {
                    val max = context.resources.displayMetrics.heightPixels - card.height - dp(24)
                    p.y = (startPos + (e.rawY - startY).toInt()).coerceIn(0, maxOf(0, max))
                    runCatching { wm?.updateViewLayout(card, p) }
                    true
                }
                else -> true
            }
        }
    }

    private fun detach() {
        root?.let { r -> runCatching { wm?.removeView(r) } }
        root = null; title = null; body = null; toggle = null; params = null
    }

    private fun levelColor(): Int = when (level) {
        RiskLevel.DANGEROUS -> 0xFFEF4444.toInt()
        RiskLevel.SUSPICIOUS -> 0xFFF59E0B.toInt()
        RiskLevel.SAFE -> 0xFF3B82F6.toInt()
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private companion object {
        const val TOP_DP = 72
        val CARD = 0xEB0F172A.toInt()
        val TEXT = 0xFFF8FAFC.toInt()
        val PARTIAL = 0xFF94A3B8.toInt()
        val MUTED = 0xFFCBD5E1.toInt()
        val RISKY = 0xFFFDE047.toInt()
    }
}

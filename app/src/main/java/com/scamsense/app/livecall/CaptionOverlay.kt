package com.scamsense.app.livecall

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.live.CallCaption

/**
 * A small floating card over the call screen that shows what the other side is saying, as
 * the on-device recogniser hears it, with the risky words marked. Needs "display over other
 * apps" (already part of the live-call setup). The text is kept in memory for this call only.
 *
 * Look: a quiet dark card with a small status chip (listening / suspicious / dangerous), older
 * lines fading out above the newest, and a capsule when shrunk. Every method may be called
 * from any thread; the views are only touched on the main thread. The card steps aside while
 * the full-screen scam warning is up, and the user can shrink it, drag it, or close it.
 */
class CaptionOverlay(context: Context) {

    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val wm = this.context.getSystemService(WindowManager::class.java)
    private val caption = CallCaption()

    private var ui: Ui? = null
    private var level = RiskLevel.SAFE
    private var collapsed = false
    private var closed = false
    /** The user closed the card on this call; the notification then offers to bring it back. */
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

    /** The views of one attached window. */
    private class Ui(
        val root: FrameLayout, val params: WindowManager.LayoutParams,
        val card: LinearLayout, val cardChip: Chip, val lines: TextView,
        val pill: LinearLayout, val pillChip: Chip, val pillText: TextView,
    )

    private fun render() {
        if (closed || caption.isEmpty) return
        val u = ui ?: attach() ?: return
        u.root.visibility = if (alertOnScreen) View.GONE else View.VISIBLE
        u.cardChip.set(level); u.pillChip.set(level)
        (u.card.background as? GradientDrawable)?.setStroke(dp(1),
            if (level == RiskLevel.DANGEROUS) 0x73FF453A else 0x1AFFFFFF)
        u.lines.text = styled()
        u.pillText.text = newest()
        val wantWidth = if (collapsed) WindowManager.LayoutParams.WRAP_CONTENT else cardWidth()
        u.card.visibility = if (collapsed) View.GONE else View.VISIBLE
        u.pill.visibility = if (collapsed) View.VISIBLE else View.GONE
        if (u.params.width != wantWidth) {
            u.params.width = wantWidth
            runCatching { wm?.updateViewLayout(u.root, u.params) }
        }
    }

    /** Oldest line faintest, newest brightest (the sentence still being spoken is the newest). */
    private fun styled(): CharSequence {
        val items = caption.shown + listOfNotNull(caption.partial.takeIf { it.isNotEmpty() })
        val sb = SpannableStringBuilder()
        items.forEachIndexed { i, text ->
            if (sb.isNotEmpty()) sb.append('\n')
            val start = sb.length
            sb.append(text)
            val fade = when (items.size - 1 - i) { 0 -> 0xFFFFFFFF; 1 -> 0x9EFFFFFF; else -> 0x61FFFFFF }.toInt()
            sb.setSpan(ForegroundColorSpan(fade), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            for (r in CallCaption.riskyRanges(text)) {
                sb.setSpan(ForegroundColorSpan(RISKY), start + r.first, start + r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), start + r.first, start + r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }

    private fun newest(): String = caption.partial.ifEmpty { caption.shown.lastOrNull().orEmpty() }

    private fun attach(): Ui? {
        if (!ScamAlert.canShowOnTop(context) || wm == null) return null

        // ---- expanded card
        val cardChip = Chip(context)
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(cardChip)
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(IconButton(context, IconButton.Kind.COLLAPSE, "ย่อ") { collapsed = true; render() })
            addView(IconButton(context, IconButton.Kind.CLOSE, "ปิดคำพูดบนจอ") {
                closed = true; closedByUser = true; detach(); onUserClosed?.invoke()
            })
        }
        val lines = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setLineSpacing(0f, 1.28f)
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, dp(8), dp(6), 0)
        }
        val foot = TextView(context).apply {
            text = "ถอดจากเสียง · อาจคลาดเคลื่อน"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(0x61EBEBF5)
            setPadding(0, dp(6), 0, 0)
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(8), dp(14))
            background = GradientDrawable().apply {
                setColor(SURFACE); cornerRadius = dp(26).toFloat(); setStroke(dp(1), 0x1AFFFFFF)
            }
            addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(lines, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(foot)
        }

        // ---- shrunk capsule
        val pillChip = Chip(context)
        val pillText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(0xBFFFFFFF.toInt())
            maxWidth = dp(150); maxLines = 1
            ellipsize = TextUtils.TruncateAt.START // the end of what was just said
            setPadding(dp(10), 0, dp(2), 0)
        }
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(2), dp(2))
            background = GradientDrawable().apply {
                setColor(SURFACE); cornerRadius = dp(999).toFloat(); setStroke(dp(1), 0x1AFFFFFF)
            }
            addView(pillChip); addView(pillText)
            addView(IconButton(context, IconButton.Kind.EXPAND, "ขยาย") { collapsed = false; render() })
            contentDescription = "คำพูดปลายสาย แตะเพื่อขยาย"
            visibility = View.GONE
        }

        val root = FrameLayout(context).apply {
            addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(pill, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        }
        val p = WindowManager.LayoutParams(
            cardWidth(), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Never takes the keyboard or touches outside the card: the call screen keeps working.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(TOP_DP)
        }
        draggable(head, root, p, onTap = null)
        draggable(pill, root, p, onTap = { collapsed = false; render() })
        val ok = runCatching { wm.addView(root, p); true }.getOrDefault(false)
        if (!ok) { closed = true; return null } // permission withdrawn mid-call: stay out of the way
        root.alpha = 0f; root.translationY = -dp(10).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(DecelerateInterpolator()).start()
        return Ui(root, p, card, cardChip, lines, pill, pillChip, pillText).also { ui = it }
    }

    /** Dragging moves the window up or down; a tap (no movement) calls [onTap]. */
    @SuppressLint("ClickableViewAccessibility")
    private fun draggable(handle: View, window: View, p: WindowManager.LayoutParams, onTap: (() -> Unit)?) {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var startY = 0f
        var startPos = 0
        var moved = false
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = e.rawY; startPos = p.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (e.rawY - startY).toInt()
                    if (!moved && kotlin.math.abs(dy) < slop) return@setOnTouchListener true
                    moved = true
                    val max = context.resources.displayMetrics.heightPixels - window.height - dp(24)
                    p.y = (startPos + dy).coerceIn(0, maxOf(0, max))
                    runCatching { wm?.updateViewLayout(window, p) }
                }
                MotionEvent.ACTION_UP -> if (!moved) onTap?.invoke()
            }
            true
        }
    }

    private fun detach() {
        ui?.let { u -> runCatching { wm?.removeView(u.root) } }
        ui = null
    }

    private fun cardWidth(): Int = context.resources.displayMetrics.widthPixels - dp(24)

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    // ------------------------------------------------------------------ parts

    /** Status chip: a dot and a word, tinted by the risk level. */
    private class Chip(context: Context) : LinearLayout(context) {
        private val density = context.resources.displayMetrics.density
        private val dot = View(context)
        private val label = TextView(context)
        private val bg = GradientDrawable().apply { cornerRadius = 999 * density }
        private val dotBg = GradientDrawable().apply { shape = GradientDrawable.OVAL }

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(9), px(4), px(11), px(4))
            background = bg
            dot.background = dotBg
            addView(dot, LayoutParams(px(7), px(7)).apply { marginEnd = px(7) })
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            label.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            addView(label)
        }

        fun set(level: RiskLevel) {
            val (color, text) = when (level) {
                RiskLevel.SAFE -> 0xFF30D158.toInt() to "กำลังฟัง"
                RiskLevel.SUSPICIOUS -> 0xFFFF9F0A.toInt() to "น่าสงสัย"
                RiskLevel.DANGEROUS -> 0xFFFF453A.toInt() to "อันตราย · อย่าโอนเงิน"
            }
            if (label.text == text) return
            label.text = text
            label.setTextColor(color)
            dotBg.setColor(color)
            bg.setColor((color and 0x00FFFFFF) or 0x2E000000)
        }

        private fun px(v: Int) = (v * density).toInt()
    }

    /** A round grey button with a drawn glyph: 30 dp to the eye, 44 dp to the finger. */
    private class IconButton(context: Context, private val kind: Kind, label: String, onClick: () -> Unit) : View(context) {
        enum class Kind { COLLAPSE, EXPAND, CLOSE }

        private val density = context.resources.displayMetrics.density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x47767680 }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xBFEBEBF5.toInt(); style = Paint.Style.STROKE
            strokeWidth = 2.2f * density; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        private val path = Path()

        init {
            contentDescription = label
            isClickable = true
            setOnClickListener { onClick() }
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val s = (44 * density).toInt()
            setMeasuredDimension(s, s)
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f; val cy = height / 2f
            canvas.drawCircle(cx, cy, 15 * density, fill)
            val a = 4.5f * density
            path.reset()
            when (kind) {
                Kind.COLLAPSE -> { path.moveTo(cx - a, cy - a / 2.2f); path.lineTo(cx, cy + a / 2.2f); path.lineTo(cx + a, cy - a / 2.2f) }
                Kind.EXPAND -> { path.moveTo(cx - a, cy + a / 2.2f); path.lineTo(cx, cy - a / 2.2f); path.lineTo(cx + a, cy + a / 2.2f) }
                Kind.CLOSE -> {
                    val c = a * 0.85f
                    path.moveTo(cx - c, cy - c); path.lineTo(cx + c, cy + c)
                    path.moveTo(cx + c, cy - c); path.lineTo(cx - c, cy + c)
                }
            }
            canvas.drawPath(path, stroke)
        }
    }

    private companion object {
        const val TOP_DP = 72
        /** Near-opaque dark grey (no system blur: cross-window blur is not on every phone). */
        val SURFACE = 0xF51C1C1E.toInt()
        val RISKY = 0xFFFFD60A.toInt()
    }
}

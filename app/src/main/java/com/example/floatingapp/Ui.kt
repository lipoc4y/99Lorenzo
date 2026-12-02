package com.example.floatingapp

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.sin

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun c(h: Long): Int = h.toInt()

object D {
    @JvmField
    var density: Float = 3f
}

fun dp(v: Int): Int = (v * D.density + 0.5f).toInt()
fun dpf(v: Int): Float = v * D.density

fun withAlpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

fun luminance(color: Int): Float {
    return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
}

fun onColor(color: Int): Int = if (luminance(color) > 0.62f) c(0xFF111111) else Color.WHITE

class Palette(val dark: Boolean) {
    val bg: Int = if (dark) c(0xFF0D1117) else c(0xFFF2F4F8)
    val nav: Int = if (dark) c(0xFF121821) else c(0xFFFFFFFF)
    val surface: Int = if (dark) c(0xFF171C25) else c(0xFFFFFFFF)
    val surface2: Int = if (dark) c(0xFF222936) else c(0xFFE8ECF3)
    val text: Int = if (dark) c(0xFFECEFF4) else c(0xFF12161C)
    val sub: Int = if (dark) c(0xFF9AA4B2) else c(0xFF5B6675)
    val divider: Int = if (dark) c(0xFF2A313D) else c(0xFFDDE2EA)
    val accent: Int = if (dark) c(0xFF34D399) else c(0xFF059669)
    val onAccent: Int = if (dark) c(0xFF04251B) else c(0xFFFFFFFF)
    val danger: Int = c(0xFFEF5350)

    companion object {
        fun of(ctx: Context, mode: Int): Palette {
            val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val dark = when (mode) {
                1 -> false
                2 -> true
                else -> night
            }
            return Palette(dark)
        }
    }
}

// ---------- Drawable ----------

fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeW: Int = 0): GradientDrawable {
    val g = GradientDrawable()
    g.shape = GradientDrawable.RECTANGLE
    g.cornerRadius = radius
    g.setColor(color)
    if (strokeW > 0) g.setStroke(strokeW, stroke)
    return g
}

fun circleDrawable(color: Int): GradientDrawable {
    val g = GradientDrawable()
    g.shape = GradientDrawable.OVAL
    g.setColor(color)
    return g
}

fun rippleRounded(color: Int, radius: Float, rip: Int): Drawable {
    val base = rounded(color, radius)
    val mask = rounded(Color.BLACK, radius)
    return RippleDrawable(ColorStateList.valueOf(rip), base, mask)
}

class NavIcon(private val kind: Int, var color: Int) : Drawable() {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()) / 24f
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(s, s)
        stroke.color = color
        stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = 2f
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        fill.color = color
        fill.style = Paint.Style.FILL
        when (kind) {
            0 -> {
                val roof = Path()
                roof.moveTo(3f, 11f)
                roof.lineTo(12f, 3.5f)
                roof.lineTo(21f, 11f)
                canvas.drawPath(roof, stroke)
                val body = Path()
                body.moveTo(5.5f, 9.5f)
                body.lineTo(5.5f, 20f)
                body.lineTo(18.5f, 20f)
                body.lineTo(18.5f, 9.5f)
                canvas.drawPath(body, stroke)
                canvas.drawLine(10f, 20f, 10f, 14f, stroke)
                canvas.drawLine(14f, 20f, 14f, 14f, stroke)
                canvas.drawLine(10f, 14f, 14f, 14f, stroke)
            }
            1 -> {
                canvas.drawRoundRect(RectF(4f, 4f, 10.5f, 10.5f), 1.8f, 1.8f, stroke)
                canvas.drawRoundRect(RectF(13.5f, 4f, 20f, 10.5f), 1.8f, 1.8f, stroke)
                canvas.drawRoundRect(RectF(4f, 13.5f, 10.5f, 20f), 1.8f, 1.8f, stroke)
                canvas.drawRoundRect(RectF(13.5f, 13.5f, 20f, 20f), 1.8f, 1.8f, stroke)
            }
            2 -> {
                canvas.drawCircle(12f, 12f, 9f, stroke)
                canvas.drawCircle(8f, 10f, 1.3f, fill)
                canvas.drawCircle(12f, 7.5f, 1.3f, fill)
                canvas.drawCircle(16f, 10f, 1.3f, fill)
                canvas.drawCircle(8.5f, 15f, 1.3f, fill)
            }
            3 -> {
                canvas.drawCircle(12f, 12f, 9f, stroke)
                canvas.drawLine(3f, 12f, 21f, 12f, stroke)
                canvas.drawOval(RectF(7.5f, 3f, 16.5f, 21f), stroke)
            }
            4 -> {
                canvas.drawCircle(12f, 12f, 3f, stroke)
                canvas.drawCircle(12f, 12f, 6.5f, stroke)
                for (i in 0 until 8) {
                    val a = i * (Math.PI / 4.0)
                    val x1 = (12.0 + 6.5 * cos(a)).toFloat()
                    val y1 = (12.0 + 6.5 * sin(a)).toFloat()
                    val x2 = (12.0 + 9.6 * cos(a)).toFloat()
                    val y2 = (12.0 + 9.6 * sin(a)).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, stroke)
                }
            }
            5 -> {
                canvas.drawCircle(12f, 12f, 9f, stroke)
                canvas.drawCircle(12f, 7.8f, 1.2f, fill)
                canvas.drawLine(12f, 11f, 12f, 17f, stroke)
            }
            else -> {
                canvas.drawLine(12f, 5f, 12f, 19f, stroke)
                canvas.drawLine(5f, 12f, 19f, 12f, stroke)
            }
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

// ---------- Bubble ----------

fun bubbleBg(s: Store, sizePx: Int): GradientDrawable {
    val g = GradientDrawable()
    val r = sizePx * 0.3f
    when (s.shape) {
        0 -> g.shape = GradientDrawable.OVAL
        1 -> {
            g.shape = GradientDrawable.RECTANGLE
            g.cornerRadius = r
        }
        2 -> {
            g.shape = GradientDrawable.RECTANGLE
            g.cornerRadius = sizePx * 0.1f
        }
        else -> {
            g.shape = GradientDrawable.RECTANGLE
            val big = sizePx * 0.5f
            val small = sizePx * 0.12f
            g.cornerRadii = floatArrayOf(big, big, small, small, big, big, small, small)
        }
    }
    if (s.bstyle == 0) {
        g.setColor(s.color)
    } else {
        g.setColor(withAlpha(s.color, 0x2A))
        g.setStroke(maxOf(2, (sizePx * 0.05f).toInt()), withAlpha(s.color, 0xE0))
    }
    return g
}

fun styleBubble(t: TextView, s: Store, sizePx: Int) {
    t.background = bubbleBg(s, sizePx)
    t.gravity = Gravity.CENTER
    t.text = s.icon
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx * 0.4f)
    t.setTextColor(if (s.bstyle == 0) onColor(s.color) else s.color)
    t.includeFontPadding = false
    t.alpha = s.alpha / 100f
}

// ---------- View builders ----------

fun Context.tv(text: String, sp: Float, color: Int, bold: Boolean = false): TextView {
    val t = TextView(this)
    t.text = text
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    t.setTextColor(color)
    if (bold) t.typeface = Typeface.DEFAULT_BOLD
    return t
}

fun lp(
    w: Int = MATCH, h: Int = WRAP, weight: Float = 0f,
    l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0
): LinearLayout.LayoutParams {
    val p = LinearLayout.LayoutParams(w, h, weight)
    p.setMargins(l, t, r, b)
    return p
}

fun Context.vbox(): LinearLayout {
    val l = LinearLayout(this)
    l.orientation = LinearLayout.VERTICAL
    return l
}

fun Context.hbox(): LinearLayout {
    val l = LinearLayout(this)
    l.orientation = LinearLayout.HORIZONTAL
    l.gravity = Gravity.CENTER_VERTICAL
    return l
}

fun Context.card(p: Palette): LinearLayout {
    val l = vbox()
    l.background = rounded(p.surface, dpf(18), p.divider, dp(1))
    l.setPadding(dp(16), dp(14), dp(16), dp(14))
    return l
}

fun Context.sectionTitle(p: Palette, text: String): TextView {
    val t = tv(text.uppercase(), 11.5f, p.accent, true)
    t.letterSpacing = 0.08f
    t.setPadding(0, dp(2), 0, dp(8))
    return t
}

fun Context.divider(p: Palette): View {
    val v = View(this)
    v.setBackgroundColor(p.divider)
    v.layoutParams = lp(MATCH, dp(1), 0f, 0, dp(6), 0, dp(6))
    return v
}

fun Context.button(label: String, bg: Int, fg: Int, onClick: () -> Unit): TextView {
    val t = tv(label, 14f, fg, true)
    t.gravity = Gravity.CENTER
    t.setPadding(dp(16), dp(12), dp(16), dp(12))
    t.background = rippleRounded(bg, dpf(14), 0x33FFFFFF)
    t.isClickable = true
    t.setOnClickListener { onClick() }
    return t
}

fun Context.inputC(bg: Int, fg: Int, hintColor: Int, accent: Int, hint: String, text: String): EditText {
    val e = EditText(this)
    e.setText(text)
    e.hint = hint
    e.setHintTextColor(hintColor)
    e.setTextColor(fg)
    e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
    e.setSingleLine()
    e.background = rounded(bg, dpf(12))
    e.setPadding(dp(14), dp(10), dp(14), dp(10))
    e.highlightColor = withAlpha(accent, 90)
    if (Build.VERSION.SDK_INT >= 29) {
        val cur = GradientDrawable()
        cur.setColor(accent)
        cur.setSize(dp(2), dp(20))
        e.textCursorDrawable = cur
    }
    return e
}

fun Context.input(p: Palette, hint: String, text: String): EditText =
    inputC(p.surface2, p.text, p.sub, p.accent, hint, text)

fun Context.chipRowC(
    options: List<String>, selected: Int,
    textOff: Int, bgOff: Int, textOn: Int, bgOn: Int,
    onSelect: (Int) -> Unit
): View {
    val scroll = HorizontalScrollView(this)
    scroll.isHorizontalScrollBarEnabled = false
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    scroll.addView(row, FrameLayout.LayoutParams(WRAP, WRAP))
    val views = ArrayList<TextView>()
    var sel = selected
    fun restyle() {
        for (i in views.indices) {
            val on = i == sel
            views[i].setTextColor(if (on) textOn else textOff)
            views[i].background = rounded(if (on) bgOn else bgOff, dpf(20))
        }
    }
    for (i in options.indices) {
        val t = tv(options[i], 13f, textOff, true)
        t.setPadding(dp(14), dp(8), dp(14), dp(8))
        t.setOnClickListener {
            sel = i
            restyle()
            onSelect(i)
        }
        row.addView(t, lp(WRAP, WRAP, 0f, 0, 0, dp(8), 0))
        views.add(t)
    }
    restyle()
    return scroll
}

fun Context.chips(p: Palette, options: List<String>, selected: Int, onSelect: (Int) -> Unit): View =
    chipRowC(options, selected, p.text, p.surface2, p.onAccent, p.accent, onSelect)

fun Context.swatches(p: Palette, colors: IntArray, selected: Int, onPick: (Int) -> Unit): View {
    val scroll = HorizontalScrollView(this)
    scroll.isHorizontalScrollBarEnabled = false
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    scroll.addView(row, FrameLayout.LayoutParams(WRAP, WRAP))
    val views = ArrayList<View>()
    var sel = selected
    fun restyle() {
        for (i in views.indices) {
            val g = circleDrawable(colors[i])
            if (colors[i] == sel) g.setStroke(dp(3), p.text) else g.setStroke(dp(1), p.divider)
            views[i].background = g
        }
    }
    for (i in colors.indices) {
        val v = View(this)
        v.setOnClickListener {
            sel = colors[i]
            restyle()
            onPick(colors[i])
        }
        row.addView(v, lp(dp(34), dp(34), 0f, dp(2), dp(2), dp(10), dp(2)))
        views.add(v)
    }
    restyle()
    return scroll
}

fun Context.slider(
    p: Palette, label: String, unit: String, min: Int, max: Int, value: Int,
    onChange: (Int) -> Unit
): View {
    val box = vbox()
    val head = hbox()
    val vt = tv("$value$unit", 13f, p.text, true)
    head.addView(tv(label, 13f, p.sub), lp(0, WRAP, 1f))
    head.addView(vt)
    box.addView(head)
    val sb = SeekBar(this)
    sb.max = max - min
    sb.progress = value.coerceIn(min, max) - min
    sb.progressTintList = ColorStateList.valueOf(p.accent)
    sb.thumbTintList = ColorStateList.valueOf(p.accent)
    sb.progressBackgroundTintList = ColorStateList.valueOf(p.divider)
    sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            vt.text = "${progress + min}$unit"
            if (fromUser) onChange(progress + min)
        }

        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    })
    box.addView(sb, lp(MATCH, WRAP, 0f, 0, dp(4), 0, dp(4)))
    return box
}

fun Context.switchRow(
    p: Palette, title: String, sub: String, checked: Boolean,
    onChange: (Boolean) -> Unit
): View {
    val row = hbox()
    val col = vbox()
    col.addView(tv(title, 15f, p.text, true))
    if (sub.isNotEmpty()) col.addView(tv(sub, 12f, p.sub))
    row.addView(col, lp(0, WRAP, 1f))
    val sw = Switch(this)
    sw.isChecked = checked
    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    sw.thumbTintList = ColorStateList(states, intArrayOf(p.accent, p.sub))
    sw.trackTintList = ColorStateList(states, intArrayOf(withAlpha(p.accent, 110), p.surface2))
    sw.setOnCheckedChangeListener { _, v -> onChange(v) }
    row.addView(sw)
    row.setPadding(0, dp(6), 0, dp(6))
    return row
}

fun Context.choiceRow(p: Palette, title: String, value: String, onClick: () -> Unit): View {
    val row = hbox()
    row.addView(tv(title, 15f, p.text, true), lp(0, WRAP, 1f))
    row.addView(tv(value, 13f, p.accent, true))
    row.addView(tv("  ›", 18f, p.sub))
    row.setPadding(0, dp(12), 0, dp(12))
    row.isClickable = true
    row.setOnClickListener { onClick() }
    return row
}

fun Context.kvRow(p: Palette, key: String, value: String): LinearLayout {
    val row = hbox()
    row.addView(tv(key, 13f, p.sub), lp(0, WRAP, 1f))
    row.addView(tv(value, 13f, p.text, true))
    row.setPadding(0, dp(5), 0, dp(5))
    return row
}

fun Context.shortcutIcon(sc: Shortcut): View {
    if (sc.type == "app") {
        try {
            val d = packageManager.getApplicationIcon(sc.target)
            val iv = ImageView(this)
            iv.setImageDrawable(d)
            return iv
        } catch (e: Exception) {
        }
    }
    val colors = intArrayOf(
        c(0xFF1E88E5), c(0xFF43A047), c(0xFFFB8C00), c(0xFF8E24AA),
        c(0xFFD81B60), c(0xFF00897B), c(0xFF5E35B1), c(0xFFE53935)
    )
    val col = colors[(sc.name.hashCode() and 0x7fffffff) % colors.size]
    val t = tv(if (sc.name.isNotEmpty()) sc.name.substring(0, 1).uppercase() else "?", 18f, Color.WHITE, true)
    t.gravity = Gravity.CENTER
    t.background = circleDrawable(col)
    return t
}

class MaxHeightScroll(ctx: Context, private val maxH: Int) : ScrollView(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
    }
}

class KeyRoot(ctx: Context) : FrameLayout(ctx) {
    var onBack: (() -> Unit)? = null
    var onOutside: (() -> Unit)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && onBack != null) {
            if (event.action == KeyEvent.ACTION_UP) onBack?.invoke()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_OUTSIDE) {
            onOutside?.invoke()
            return true
        }
        return super.onTouchEvent(event)
    }
}

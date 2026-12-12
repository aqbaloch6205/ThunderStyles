package com.thunder.styles

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.provider.Settings
import android.view.View
import android.view.ViewOutlineProvider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Always-on display: ids and Settings keys. Styles writes them, the ROM (SystemUI / engine AOD hook) reads them.
 * Settings.System: everything below except MASTER. Settings.Secure: MASTER (the same key the system AOD switch uses).
 */
internal object AodKeys {
    /** Settings.Secure, 0 / 1: the system's own always-on switch. Needs WRITE_SECURE_SETTINGS (platform key). */
    const val MASTER = "doze_always_on"

    const val STYLE = "thunder_aod_clock_style"          // 0 .. AodClock.COUNT - 1
    const val COLOR = "thunder_aod_clock_color"          // 0 .. AodColors.COUNT - 1
    const val DATE = "thunder_aod_show_date"             // 0 / 1
    const val NOTIFS = "thunder_aod_show_notifications"  // 0 / 1
    const val BATTERY = "thunder_aod_show_battery"       // 0 / 1

    const val SCHEDULE = "thunder_aod_schedule"          // 0 / 1: Styles flips MASTER by the clock
    const val START = "thunder_aod_schedule_start"       // minutes after midnight
    const val END = "thunder_aod_schedule_end"

    const val DEFAULT_START = 22 * 60
    const val DEFAULT_END = 7 * 60
}

internal object AodClock {
    const val COUNT = 8
    const val DEFAULT = 0
    val NAMES = arrayOf("Classic", "Stacked", "Thin", "Outline", "Mono", "Analog", "Thunder", "Words")
    val TAGS = arrayOf("", "", "", "Unique", "", "", "Premium", "Unique")
}

internal object AodColors {
    const val COUNT = 7
    const val DEFAULT = 0

    /** The last one is the Thunder gradient (ice blue to violet). */
    const val THUNDER = 6
    val NAMES = arrayOf("White", "Ice", "Violet", "Amber", "Mint", "Rose", "Thunder")
    val RGB = intArrayOf(
        0xFFFFFF, 0xBFE3FF, 0xC7B8FF, 0xFFD08A, 0xA8F0D0, 0xFFB3C7, 0xBFE3FF
    )
    const val GRAD_FROM = 0xBFE3FF
    const val GRAD_TO = 0xC7B8FF
}

/**
 * The AOD picture: a black screen with the chosen clock, and (when [compact] is false) the date, notification
 * icons and battery line below it. Used big on the AOD page and small on every clock tile.
 * [fixed] freezes the time at 10:08 (tiles); otherwise it follows the clock, once a minute.
 */
internal class AodScreen(
    ctx: Context,
    var clockStyle: Int,
    var colorIdx: Int,
    private val compact: Boolean,
    private val fixed: Boolean,
    private val cornerDp: Int
) : View(ctx) {
    var showDate = true
        set(v) { field = v; invalidate() }
    var showNotifs = true
        set(v) { field = v; invalidate() }
    var showBattery = true
        set(v) { field = v; invalidate() }

    /** Full-screen AOD kind: the dimmed artwork instead of pure black. */
    var fullScreen = false
        set(v) { field = v; invalidate() }
    var batteryPct = 80
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var shader: Shader? = null
    private var shaderW = -1f

    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, v.context.dp(cornerDp).toFloat())
        }
    }

    fun setStyle(i: Int, c: Int) {
        clockStyle = i
        colorIdx = c
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!fixed) tick.run()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    /** Ink for the clock: the chosen colour (or the Thunder gradient), slightly dimmed like a real AOD. */
    private fun ink(alpha: Float = 1f) {
        p.reset()
        p.isAntiAlias = true
        val i = colorIdx.coerceIn(0, AodColors.COUNT - 1)
        p.shader = if (i == AodColors.THUNDER) shader else null
        p.color = AodColors.RGB[i] or 0xFF000000.toInt()
        p.alpha = (255f * 0.92f * alpha).toInt().coerceIn(0, 255)
    }

    private fun fit(s: String, size: Float, maxW: Float): Float {
        p.textSize = size
        val mw = p.measureText(s)
        return if (mw > maxW) size * maxW / mw else size
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return
        if (shaderW != w) {
            shader = LinearGradient(0f, 0f, w, 0f, AodColors.GRAD_FROM or 0xFF000000.toInt(), AodColors.GRAD_TO or 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            shaderW = w
        }

        // background
        if (fullScreen && !compact) {
            bg.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF0B1636.toInt(), 0xFF170C30.toInt(), 0xFF03040A.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, bg)
            bg.shader = null
        } else {
            c.drawColor(0xFF000000.toInt())
        }

        val cal = Calendar.getInstance()
        val hour = if (fixed) 10 else cal.get(Calendar.HOUR_OF_DAY)
        val min = if (fixed) 8 else cal.get(Calendar.MINUTE)
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        val is24 = !fixed && android.text.format.DateFormat.is24HourFormat(context)
        val hh = if (is24) String.format(Locale.US, "%02d", hour) else h12.toString()
        val mm = String.format(Locale.US, "%02d", min)

        val top = if (compact) h * 0.16f else h * 0.12f
        val bottom = drawClock(c, w, top, hh, mm, hour, min)

        if (compact) return

        var y = bottom + w * 0.10f
        if (showDate) {
            ink(0.72f)
            p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            p.textAlign = Paint.Align.CENTER
            p.textSize = w * 0.055f
            c.drawText(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date()), w / 2f, y, p)
            y += w * 0.11f
        }
        if (showNotifs) {
            // three notification icons, drawn as quiet outlines
            ink(0.55f)
            p.style = Paint.Style.STROKE
            p.strokeWidth = maxOf(1.2f, w * 0.008f)
            val r = w * 0.032f
            val gap = w * 0.095f
            for (k in -1..1) c.drawCircle(w / 2f + k * gap, y, r, p)
            ink(0.55f)
            c.drawCircle(w / 2f - gap, y, r * 0.38f, p.apply { style = Paint.Style.FILL })
        }
        if (showBattery) {
            ink(0.62f)
            p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            p.textAlign = Paint.Align.CENTER
            p.textSize = w * 0.046f
            val by = h - w * 0.13f
            val label = "$batteryPct%"
            c.drawText(label, w / 2f + w * 0.035f, by, p)
            // small battery outline left of the number
            val tw = p.measureText(label)
            val bx = w / 2f + w * 0.035f - tw / 2f - w * 0.075f
            val bh = w * 0.04f
            val bw = w * 0.065f
            ink(0.62f)
            p.style = Paint.Style.STROKE
            p.strokeWidth = maxOf(1f, w * 0.006f)
            rect.set(bx, by - bh * 1.05f, bx + bw, by - bh * 0.05f)
            c.drawRoundRect(rect, bh * 0.25f, bh * 0.25f, p)
            p.style = Paint.Style.FILL
            val inset = w * 0.01f
            rect.set(bx + inset, by - bh * 1.05f + inset, bx + inset + (bw - 2 * inset) * batteryPct / 100f, by - bh * 0.05f - inset)
            c.drawRect(rect, p)
        }
    }

    /** Draws the clock in the chosen style from [top] down; returns the y of its lowest edge. */
    private fun drawClock(c: Canvas, w: Float, top: Float, hh: String, mm: String, hour: Int, min: Int): Float {
        val cx = w / 2f
        val maxW = w * 0.86f
        when (clockStyle) {
            1, 3 -> {
                // Stacked / Outline: hours over minutes
                val outline = clockStyle == 3
                ink()
                p.typeface = Typeface.create(if (outline) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
                p.textAlign = Paint.Align.CENTER
                val size = minOf(fit("00", w * 0.40f, maxW), w * 0.40f)
                p.textSize = size
                val b1 = top + size * 0.80f
                val b2 = b1 + size * 0.86f
                for (k in 0..1) {
                    ink(if (k == 0) 1f else 0.62f)
                    p.typeface = Typeface.create(if (outline) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
                    p.textAlign = Paint.Align.CENTER
                    p.textSize = size
                    if (outline) {
                        p.style = Paint.Style.STROKE
                        p.strokeWidth = maxOf(1.4f, w * 0.007f)
                    }
                    c.drawText(if (k == 0) hh else mm, cx, if (k == 0) b1 else b2, p)
                }
                return b2 + size * 0.10f
            }
            2 -> {
                ink()
                p.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
                p.textAlign = Paint.Align.CENTER
                p.letterSpacing = 0.06f
                val size = fit("$hh:$mm", w * 0.30f, maxW)
                p.textSize = size
                val b = top + size * 0.80f
                c.drawText("$hh:$mm", cx, b, p)
                return b + size * 0.12f
            }
            4 -> {
                ink()
                p.typeface = Typeface.MONOSPACE
                p.isFakeBoldText = true
                p.textAlign = Paint.Align.CENTER
                val s = "$hh:$mm"
                val size = fit(s, w * 0.24f, maxW * 0.92f)
                p.textSize = size
                val tw = p.measureText(s)
                val b = top + size * 1.10f
                c.drawText(s, cx, b, p)
                // two hairlines frame the numbers
                ink(0.55f)
                p.style = Paint.Style.STROKE
                p.strokeWidth = maxOf(1f, w * 0.005f)
                val half = tw / 2f + w * 0.03f
                c.drawLine(cx - half, top, cx + half, top, p)
                val ly = b + size * 0.30f
                c.drawLine(cx - half, ly, cx + half, ly, p)
                return ly
            }
            5 -> {
                // Analog: thin ring, four long ticks, two hands
                val r = w * 0.24f
                val cy = top + r
                ink(0.5f)
                p.style = Paint.Style.STROKE
                p.strokeWidth = maxOf(1f, w * 0.005f)
                c.drawCircle(cx, cy, r, p)
                for (k in 0 until 12) {
                    val a = Math.toRadians(k * 30.0 - 90.0)
                    val len = if (k % 3 == 0) r * 0.16f else r * 0.07f
                    ink(if (k % 3 == 0) 0.9f else 0.5f)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = maxOf(1f, w * (if (k % 3 == 0) 0.008f else 0.005f))
                    p.strokeCap = Paint.Cap.ROUND
                    val x1 = cx + Math.cos(a).toFloat() * (r - len)
                    val y1 = cy + Math.sin(a).toFloat() * (r - len)
                    val x2 = cx + Math.cos(a).toFloat() * (r - r * 0.04f)
                    val y2 = cy + Math.sin(a).toFloat() * (r - r * 0.04f)
                    c.drawLine(x1, y1, x2, y2, p)
                }
                val ha = Math.toRadians((((hour % 12) + min / 60.0) * 30.0) - 90.0)
                val ma = Math.toRadians(min * 6.0 - 90.0)
                ink()
                p.style = Paint.Style.STROKE
                p.strokeCap = Paint.Cap.ROUND
                p.strokeWidth = maxOf(2f, w * 0.018f)
                c.drawLine(cx, cy, cx + Math.cos(ha).toFloat() * r * 0.50f, cy + Math.sin(ha).toFloat() * r * 0.50f, p)
                p.strokeWidth = maxOf(1.6f, w * 0.012f)
                c.drawLine(cx, cy, cx + Math.cos(ma).toFloat() * r * 0.78f, cy + Math.sin(ma).toFloat() * r * 0.78f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(cx, cy, w * 0.014f, p)
                return cy + r
            }
            6 -> {
                // Thunder: hours, a lightning bolt where the colon is, minutes
                ink()
                p.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                var size = w * 0.30f
                p.textSize = size
                var hw = p.measureText(hh)
                var mw = p.measureText(mm)
                var gap = size * 0.60f
                val total = hw + gap + mw
                if (total > maxW) {
                    size *= maxW / total
                    p.textSize = size
                    hw = p.measureText(hh)
                    mw = p.measureText(mm)
                    gap = size * 0.60f
                }
                val x0 = cx - (hw + gap + mw) / 2f
                val b = top + size * 0.82f
                p.textAlign = Paint.Align.LEFT
                c.drawText(hh, x0, b, p)
                c.drawText(mm, x0 + hw + gap, b, p)
                // the bolt, in a unit box scaled to the digit height
                val bh = size * 0.88f
                val bw = size * 0.38f
                val bx = x0 + hw + gap / 2f - bw / 2f
                val by = b - size * 0.80f
                path.reset()
                path.moveTo(bx + bw * 0.64f, by)
                path.lineTo(bx + bw * 0.08f, by + bh * 0.56f)
                path.lineTo(bx + bw * 0.46f, by + bh * 0.56f)
                path.lineTo(bx + bw * 0.32f, by + bh)
                path.lineTo(bx + bw * 0.94f, by + bh * 0.38f)
                path.lineTo(bx + bw * 0.54f, by + bh * 0.38f)
                path.close()
                p.style = Paint.Style.FILL
                c.drawPath(path, p)
                return b + size * 0.12f
            }
            7 -> {
                // Words: "Ten past / ten"
                val (l1, l2) = words(hour, min)
                ink()
                p.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                p.textAlign = Paint.Align.CENTER
                var size = w * 0.15f
                size = minOf(fit(l1, size, maxW), fit(l2, size, maxW))
                p.textSize = size
                val b1 = top + size * 0.85f
                val b2 = b1 + size * 1.08f
                c.drawText(l1, cx, b1, p)
                ink(0.62f)
                p.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                p.textAlign = Paint.Align.CENTER
                p.textSize = size
                c.drawText(l2, cx, b2, p)
                return b2 + size * 0.2f
            }
            else -> {
                // Classic: one line, light weight
                ink()
                p.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                p.textAlign = Paint.Align.CENTER
                val s = "$hh:$mm"
                val size = fit(s, w * 0.28f, maxW)
                p.textSize = size
                val b = top + size * 0.80f
                c.drawText(s, cx, b, p)
                return b + size * 0.12f
            }
        }
    }

    private fun words(hour: Int, min: Int): Pair<String, String> {
        val names = arrayOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven")
        var r = ((min + 2) / 5) * 5
        var hr = hour
        if (r == 60) { r = 0; hr += 1 }
        fun hw(x: Int) = names[((x % 12) + 12) % 12]
        fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
        return when {
            r == 0 -> Pair(cap(hw(hr)), "o'clock")
            r <= 30 -> {
                val phrase = when (r) {
                    5 -> "five past"
                    10 -> "ten past"
                    15 -> "quarter past"
                    20 -> "twenty past"
                    25 -> "twenty-five past"
                    else -> "half past"
                }
                Pair(cap(phrase), hw(hr))
            }
            else -> {
                val phrase = when (60 - r) {
                    25 -> "twenty-five to"
                    20 -> "twenty to"
                    15 -> "quarter to"
                    10 -> "ten to"
                    else -> "five to"
                }
                Pair(cap(phrase), hw(hr + 1))
            }
        }
    }
}

/**
 * Turns the always-on display on and off by the clock. Styles is a persistent app on the ROM, so a receiver registered
 * once for the minute tick is enough: no alarms, no extra permission. It only writes on a change of the wanted state, so a
 * manual switch in between is respected until the next start / end time.
 */
internal object AodSchedule {
    private const val LAST = "aod_schedule_last"
    private var started = false

    fun start(app: Application) {
        if (started) return
        started = true
        try {
            val f = IntentFilter(Intent.ACTION_TIME_TICK).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            app.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) { tick(c, false) }
            }, f, Context.RECEIVER_NOT_EXPORTED)
        } catch (t: Throwable) {
            Log2.e("aod schedule: receiver not registered", t)
        }
        tick(app, false)
    }

    private fun sysInt(c: Context, key: String, def: Int): Int =
        try { Settings.System.getInt(c.contentResolver, key, def) } catch (_: Throwable) { def }

    /** [force]: apply the wanted state now even if it was applied before (used when the schedule is edited). */
    fun tick(c: Context, force: Boolean) {
        val prefs = Prefs.of(c)
        if (sysInt(c, AodKeys.SCHEDULE, 0) != 1) {
            // off: forget the last state so switching it back on applies at once
            if (prefs.contains(LAST)) prefs.edit().remove(LAST).apply()
            return
        }
        val start = sysInt(c, AodKeys.START, AodKeys.DEFAULT_START)
        val end = sysInt(c, AodKeys.END, AodKeys.DEFAULT_END)
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val inside = when {
            start == end -> true
            start < end -> now in start until end
            else -> now >= start || now < end
        }
        val want = if (inside) 1 else 0
        if (!force && prefs.getInt(LAST, -1) == want) return
        val ok = try { Settings.Secure.putInt(c.contentResolver, AodKeys.MASTER, want) } catch (_: Throwable) { false }
        if (ok) {
            prefs.edit().putInt(LAST, want).apply()
            Log2.i("aod schedule: always-on = $want")
        }
    }
}

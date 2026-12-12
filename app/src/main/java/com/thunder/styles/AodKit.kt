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
    const val POSITION = "thunder_aod_clock_position"    // 0 system spot, 1 top (default, like the preview), 2 centre
    const val DATE = "thunder_aod_show_date"             // 0 / 1
    const val NOTIFS = "thunder_aod_show_notifications"  // 0 / 1
    const val BATTERY = "thunder_aod_show_battery"       // 0 / 1

    const val SCHEDULE = "thunder_aod_schedule"          // 0 / 1: Styles flips MASTER by the clock
    const val START = "thunder_aod_schedule_start"       // minutes after midnight
    const val END = "thunder_aod_schedule_end"

    const val DEFAULT_START = 22 * 60
    const val DEFAULT_END = 7 * 60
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

    /** Clock position: 0 system spot (about where the stock clock sits), 1 top, 2 centre. */
    var position = 1
        set(v) { field = v; invalidate() }

    /** Full-screen AOD kind: the dimmed artwork instead of pure black. */
    var fullScreen = false
        set(v) { field = v; invalidate() }
    var batteryPct = 80
        set(v) { field = v; invalidate() }

    private val painter = AodClockPainter()
    private var animEnter = 1f
    private var replayAnim: android.animation.ValueAnimator? = null
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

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

    /** Plays the entry of an animated clock again (the real AOD plays it every time the screen goes to AOD). */
    fun replay() {
        replayAnim?.cancel()
        if (clockStyle < AodClock.FIRST_ANIMATED || compact) { animEnter = 1f; invalidate(); return }
        replayAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1100
            interpolator = android.view.animation.DecelerateInterpolator(1.1f)
            addUpdateListener { animEnter = it.animatedValue as Float; invalidate() }
            start()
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
        replayAnim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return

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
        val is24 = !fixed && android.text.format.DateFormat.is24HourFormat(context)

        val top = if (compact) h * 0.16f else when (position) {
            0 -> h * 0.27f
            2 -> h * 0.38f
            else -> h * 0.12f
        }
        val bottom = if (clockStyle >= AodClock.FIRST_ANIMATED && !compact) {
            painter.drawAnimated(c, w, top, clockStyle, colorIdx, hour, min, hour, min, 1f, animEnter, is24, minOf(1f, animEnter * 3f))
        } else {
            painter.draw(c, w, top, clockStyle, colorIdx, hour, min, is24, 1f)
        }

        if (compact) return

        var y = bottom + w * 0.10f
        if (showDate) {
            text.reset()
            text.isAntiAlias = true
            text.color = 0xFFFFFFFF.toInt()
            text.alpha = 184
            text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            text.textAlign = Paint.Align.CENTER
            text.textSize = w * 0.055f
            c.drawText(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date()), w / 2f, y, text)
            y += w * 0.11f
        }
        if (showNotifs) {
            // three notification icons, drawn as quiet outlines
            text.reset()
            text.isAntiAlias = true
            text.color = 0xFFFFFFFF.toInt()
            text.alpha = 140
            text.style = Paint.Style.STROKE
            text.strokeWidth = maxOf(1.2f, w * 0.008f)
            val r = w * 0.032f
            val gap = w * 0.095f
            for (k in -1..1) c.drawCircle(w / 2f + k * gap, y, r, text)
            text.style = Paint.Style.FILL
            c.drawCircle(w / 2f - gap, y, r * 0.38f, text)
        }
        if (showBattery) {
            text.reset()
            text.isAntiAlias = true
            text.color = 0xFFFFFFFF.toInt()
            text.alpha = 158
            text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            text.textAlign = Paint.Align.CENTER
            text.textSize = w * 0.046f
            val by = h - w * 0.13f
            val label = "$batteryPct%"
            c.drawText(label, w / 2f + w * 0.035f, by, text)
            // small battery outline left of the number
            val tw = text.measureText(label)
            val bx = w / 2f + w * 0.035f - tw / 2f - w * 0.075f
            val bh = w * 0.04f
            val bw = w * 0.065f
            text.style = Paint.Style.STROKE
            text.strokeWidth = maxOf(1f, w * 0.006f)
            rect.set(bx, by - bh * 1.05f, bx + bw, by - bh * 0.05f)
            c.drawRoundRect(rect, bh * 0.25f, bh * 0.25f, text)
            text.style = Paint.Style.FILL
            val inset = w * 0.01f
            rect.set(bx + inset, by - bh * 1.05f + inset, bx + inset + (bw - 2 * inset) * batteryPct / 100f, by - bh * 0.05f - inset)
            c.drawRect(rect, text)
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

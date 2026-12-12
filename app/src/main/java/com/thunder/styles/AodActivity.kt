package com.thunder.styles

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/**
 * "Always-on display": the master switch, the clock style and colour, what shows under the clock, the AOD kind of the
 * live wallpapers, and a schedule. Every choice goes to Settings (see [AodKeys]) where the ROM reads it live.
 */
class AodActivity : Activity() {
    private lateinit var pal: Pal
    private var night = false

    private class ClockTile(val index: Int, val box: View, val label: TextView, val frame: GradientDrawable, val screen: AodScreen)

    private val clockTiles = ArrayList<ClockTile>()
    private val dotRings = ArrayList<GradientDrawable>()
    private lateinit var screen: AodScreen
    private lateinit var screenHolder: View
    private lateinit var master: OemSwitch
    private lateinit var colorName: TextView
    private lateinit var timeRows: View
    private lateinit var fromValue: TextView
    private lateinit var untilValue: TextView

    private var style = AodClock.DEFAULT
    private var color = AodColors.DEFAULT

    private val masterObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { syncMaster() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_page_in, R.anim.oem_page_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_page_back_in, R.anim.oem_page_out)

        night = isNight(this)
        pal = Pal(night)
        style = sysInt(AodKeys.STYLE, AodClock.DEFAULT).coerceIn(0, AodClock.COUNT - 1)
        color = sysInt(AodKeys.COLOR, AodColors.DEFAULT).coerceIn(0, AodColors.COUNT - 1)

        val root = FrameLayout(this)
        root.addView(Aurora(this, night), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            content.setPadding(0, b.top, 0, b.bottom)
            WindowInsets.CONSUMED
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }
        bar.addView(FrameLayout(this).apply {
            background = FrostDrawable(this@AodActivity, night, 22)
            setOnClickListener { finish() }
            pressScale()
            addView(Glyph(this@AodActivity, "back", pal.text), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(TextView(this).apply {
            text = "Always-on display"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(bar)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(28))
        }
        val gap = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) } }
        col.addView(masterCard(), gap())
        col.addView(previewCard(), gap())
        col.addView(clockSection(), gap())
        col.addView(colourSection(), gap())
        col.addView(positionSection(), gap())
        col.addView(showSection(), gap())
        col.addView(wallpaperSection(), gap())
        col.addView(scheduleSection(), gap())
        content.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(col)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        barsFor(night)
        refreshClock(false)
        refreshColour()
        syncMaster()
    }

    override fun onResume() {
        super.onResume()
        try {
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(AodKeys.MASTER), false, masterObserver)
        } catch (_: Throwable) {
        }
        syncMaster()
    }

    override fun onPause() {
        try { contentResolver.unregisterContentObserver(masterObserver) } catch (_: Throwable) { }
        super.onPause()
    }

    // ---- settings helpers -------------------------------------------------------------------------------------------

    private fun sysInt(key: String, def: Int): Int =
        try { Settings.System.getInt(contentResolver, key, def) } catch (_: Throwable) { def }

    private fun readMaster(): Boolean =
        try { Settings.Secure.getInt(contentResolver, AodKeys.MASTER, 0) == 1 } catch (_: Throwable) { false }

    /** Writes a Settings.System int; when that is not allowed, sends the person to the permission screen. */
    private fun put(key: String, value: Int): Boolean {
        val ok = try { Settings.System.putInt(contentResolver, key, value) } catch (_: Throwable) { false }
        if (!ok) {
            Toast.makeText(this, "Allow \"Modify system settings\" for this app, then try again", Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            } catch (_: Throwable) {
            }
        }
        return ok
    }

    private fun putMaster(on: Boolean): Boolean {
        val ok = try { Settings.Secure.putInt(contentResolver, AodKeys.MASTER, if (on) 1 else 0) } catch (_: Throwable) { false }
        if (!ok) {
            Toast.makeText(
                this,
                "Needs the platform-signed build. Test install: adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Log2.i("aod master: $on")
        }
        return ok
    }

    private fun syncMaster() {
        if (!::master.isInitialized) return
        val on = readMaster()
        if (master.checked != on) master.setChecked(on, true, false)
        if (::screenHolder.isInitialized) screenHolder.animate().alpha(if (on) 1f else 0.38f).setDuration(260).start()
    }

    private fun offTrack(): Int = if (night) 0x66FFFFFF else 0x40000000

    // ---- building blocks --------------------------------------------------------------------------------------------

    private fun newCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = FrostDrawable(this@AodActivity, night, 28)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat())
        }
    }

    private fun heading(card: LinearLayout, title: String, sub: String) {
        card.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(20), dp(16), dp(20), 0)
        })
        card.addView(TextView(this).apply {
            text = sub
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.sub)
            setPadding(dp(20), dp(2), dp(20), dp(12))
        })
    }

    /** A row with a title, a one line hint and a switch; [onSet] runs after the value was saved. */
    private fun switchRow(parent: LinearLayout, title: String, sub: String, key: String, def: Int, onSet: (Boolean) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tx.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(pal.text)
        })
        tx.addView(TextView(this).apply {
            text = sub
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.sub)
        })
        row.addView(tx, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = OemSwitch(this, pal.accent)
        sw.offTrack = offTrack()
        sw.setChecked(sysInt(key, def) == 1, false, false)
        sw.onChange = { on ->
            if (put(key, if (on) 1 else 0)) onSet(on) else sw.setChecked(!on, true, false)
        }
        row.addView(sw)
        parent.addView(row)
    }

    // ---- sections ---------------------------------------------------------------------------------------------------

    private fun masterCard(): View {
        val card = newCard()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tx.addView(TextView(this).apply {
            text = "Always-on display"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
        })
        tx.addView(TextView(this).apply {
            text = "Time and notifications while the screen is off"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.sub)
        })
        row.addView(tx, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        master = OemSwitch(this, pal.accent)
        master.offTrack = offTrack()
        master.setChecked(readMaster(), false, false)
        master.onChange = { on ->
            if (!putMaster(on)) master.setChecked(!on, true, false) else syncMaster()
        }
        row.addView(master)
        card.addView(row)
        return card
    }

    private fun previewCard(): View {
        val card = newCard()
        val holder = FrameLayout(this).apply {
            background = rounded(0xFF15171C.toInt(), 30)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        screen = AodScreen(this, style, color, false, false, 27).apply {
            position = sysInt(AodKeys.POSITION, 1).coerceIn(0, 2)
            showDate = sysInt(AodKeys.DATE, 1) == 1
            showNotifs = sysInt(AodKeys.NOTIFS, 1) == 1
            showBattery = sysInt(AodKeys.BATTERY, 1) == 1
            fullScreen = LiveApply.aodMode(this@AodActivity) == 1
            batteryPct = try {
                this@AodActivity.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(1, 100)
            } catch (_: Throwable) { 80 }
        }
        holder.addView(screen, FrameLayout.LayoutParams(dp(168), dp(168 * 2460 / 1080)))
        screenHolder = holder
        card.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(18)
        })
        card.addView(TextView(this).apply {
            text = "Live preview"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.sub)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(10), 0, dp(16))
        })
        return card
    }

    private fun clockSection(): View {
        val card = newCard()
        heading(card, "Clock style", "System keeps the stock clock, the others replace it")
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            setPadding(dp(16), 0, dp(16), 0)
        }
        for (i in 0 until AodClock.COUNT) {
            val t = clockTile(i)
            clockTiles += t
            row.addView(t.box, LinearLayout.LayoutParams(dp(TILE_W), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(12) })
        }
        val strip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            addView(row)
        }
        card.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(18) })
        strip.post {
            val b = clockTiles.firstOrNull { it.index == style }?.box ?: return@post
            strip.scrollTo((row.paddingLeft + b.left + b.width / 2 - strip.width / 2).coerceAtLeast(0), 0)
        }
        return card
    }

    private fun clockTile(index: Int): ClockTile {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true
            clipChildren = false
        }
        val frame = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(if (night) 0x28FFFFFF else 0x24283C58)
        }
        val preview = AodScreen(this, index, color, true, true, 12)
        val holder = FrameLayout(this).apply {
            background = frame
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        holder.addView(preview, FrameLayout.LayoutParams(dp(TILE_W - 10), dp(PREVIEW_H)))
        box.addView(holder, LinearLayout.LayoutParams(dp(TILE_W), ViewGroup.LayoutParams.WRAP_CONTENT))
        val label = TextView(this).apply {
            text = AodClock.NAMES[index]
            setTextColor(pal.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER_HORIZONTAL
            maxLines = 1
        }
        box.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        val tag = AodClock.TAGS[index]
        if (tag.isNotEmpty()) {
            box.addView(TextView(this).apply {
                text = tag
                setTextColor(pal.accent)
                alpha = 0.85f
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                gravity = Gravity.CENTER_HORIZONTAL
                maxLines = 1
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(1) })
        }
        box.pressScale()
        box.setOnClickListener { pickClock(index) }
        return ClockTile(index, box, label, frame, preview)
    }

    private fun pickClock(i: Int) {
        if (!put(AodKeys.STYLE, i)) return
        Log2.i("aod pick: clock=$i")
        style = i
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        refreshClock(true)
    }

    private fun refreshClock(animate: Boolean) {
        screen.setStyle(style, color)
        if (animate) screen.replay()
        for (t in clockTiles) {
            val on = t.index == style
            t.frame.setStroke(if (on) dp(3) else 0, pal.accent)
            t.label.setTextColor(if (on) pal.accent else pal.text)
            t.label.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            if (animate && on) {
                t.box.animate().cancel()
                t.box.scaleX = 0.92f
                t.box.scaleY = 0.92f
                t.box.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.4f)).start()
            }
        }
    }

    private fun colourSection(): View {
        val card = newCard()
        heading(card, "Clock colour", "Soft tones are easier on the eyes at night")
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), 0)
        }
        for (i in 0 until AodColors.COUNT) {
            val ring = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                if (i == AodColors.THUNDER) {
                    orientation = GradientDrawable.Orientation.TL_BR
                    colors = intArrayOf(AodColors.GRAD_FROM or 0xFF000000.toInt(), AodColors.GRAD_TO or 0xFF000000.toInt())
                } else {
                    setColor(AodColors.RGB[i] or 0xFF000000.toInt())
                }
            }
            dotRings += ring
            val cell = FrameLayout(this).apply {
                isClickable = true
                pressScale()
                setOnClickListener { pickColour(i) }
            }
            cell.addView(View(this).apply { background = ring }, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
            row.addView(cell, LinearLayout.LayoutParams(0, dp(44), 1f))
        }
        card.addView(row)
        colorName = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(pal.accent)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(10), 0, dp(16))
        }
        card.addView(colorName)
        return card
    }

    private fun pickColour(i: Int) {
        if (!put(AodKeys.COLOR, i)) return
        Log2.i("aod pick: colour=$i")
        color = i
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        refreshColour()
    }

    private fun refreshColour() {
        screen.setStyle(style, color)
        for (t in clockTiles) t.screen.setStyle(t.index, color)
        dotRings.forEachIndexed { i, d -> d.setStroke(if (i == color) dp(3) else dp(1), if (i == color) pal.accent else 0x33808080) }
        colorName.text = AodColors.NAMES[color]
    }

    /** Where the clock sits. Segment index -> value: Top = 1, System = 0, Centre = 2. */
    private fun positionSection(): View {
        val card = newCard()
        heading(card, "Clock position", "Top is like the preview. System follows the stock spot: lower, and it moves up when notifications come")
        val values = intArrayOf(1, 0, 2)
        val seg = Segment(this, listOf("Top", "System", "Centre"), pal, true) { i ->
            if (put(AodKeys.POSITION, values[i])) {
                screen.position = values[i]
                Log2.i("aod pick: position=${values[i]}")
            }
        }
        seg.select(values.indexOf(sysInt(AodKeys.POSITION, 1).coerceIn(0, 2)).coerceAtLeast(0), false)
        card.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = dp(20)
            rightMargin = dp(20)
            bottomMargin = dp(18)
        })
        return card
    }

    private fun showSection(): View {
        val card = newCard()
        heading(card, "Show on screen", "Off = the system's own date / icons / battery are hidden on the always-on display")
        switchRow(card, "Date", "Weekday and day", AodKeys.DATE, 1) { screen.showDate = it }
        switchRow(card, "Notification icons", "A quiet row of app icons", AodKeys.NOTIFS, 1) { screen.showNotifs = it }
        switchRow(card, "Battery", "Level at the bottom", AodKeys.BATTERY, 1) { screen.showBattery = it }
        card.addView(View(this), LinearLayout.LayoutParams(1, dp(8)))
        return card
    }

    private fun wallpaperSection(): View {
        val card = newCard()
        heading(card, "Live wallpaper on AOD", "Normal is outlines on black, Full screen is the dimmed picture")
        val seg = Segment(this, listOf("Normal", "Full screen"), pal, true) { i ->
            if (put(LiveApply.AOD_KEY, i)) {
                screen.fullScreen = i == 1
                Log2.i("aod pick: live kind=$i")
            }
        }
        seg.select(LiveApply.aodMode(this), false)
        card.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = dp(20)
            rightMargin = dp(20)
            bottomMargin = dp(18)
        })
        return card
    }

    private fun scheduleSection(): View {
        val card = newCard()
        card.addView(View(this), LinearLayout.LayoutParams(1, dp(8)))
        switchRow(card, "Schedule", "Switch the always-on display on and off by time", AodKeys.SCHEDULE, 0) { on ->
            timeRows.animate().alpha(if (on) 1f else 0.4f).setDuration(200).start()
            AodSchedule.tick(this, true)
        }
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fromValue = timeRow(rows, "From", AodKeys.START, AodKeys.DEFAULT_START)
        untilValue = timeRow(rows, "Until", AodKeys.END, AodKeys.DEFAULT_END)
        timeRows = rows
        rows.alpha = if (sysInt(AodKeys.SCHEDULE, 0) == 1) 1f else 0.4f
        card.addView(rows)
        card.addView(TextView(this).apply {
            text = "Turning it on or off by hand in between stays until the next start or end time."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.sub)
            setPadding(dp(20), dp(4), dp(20), dp(16))
        })
        return card
    }

    private fun clockText(min: Int): String {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, min / 60)
        c.set(Calendar.MINUTE, min % 60)
        return DateFormat.getTimeFormat(this).format(c.time)
    }

    private fun timeRow(parent: LinearLayout, title: String, key: String, def: Int): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            isClickable = true
            pressDim()
        }
        row.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(pal.text)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val value = TextView(this).apply {
            text = clockText(sysInt(key, def))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.accent)
        }
        row.addView(value)
        row.setOnClickListener {
            val cur = sysInt(key, def)
            TimePickerDialog(this, { _, h, m ->
                val v = h * 60 + m
                if (put(key, v)) {
                    value.text = clockText(v)
                    Log2.i("aod schedule: $key=$v")
                    AodSchedule.tick(this, true)
                }
            }, cur / 60, cur % 60, DateFormat.is24HourFormat(this)).show()
        }
        parent.addView(row)
        return value
    }

    private companion object {
        const val TILE_W = 96
        const val PREVIEW_H = 128
    }
}

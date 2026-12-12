package com.thunder.styles

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Our own live wallpaper preview + apply (instead of the system's): the live scene plays full screen, a glass panel
 * picks the state to look at (Home / Lock / AOD) and where it goes (Home screen / Lock screen / Both), then Apply.
 */
class LivePreviewActivity : Activity() {
    private lateinit var wall: LiveWall
    private var busy = false
    private var panelShown = true
    private var host: LiveHost? = null
    private var hostStarted = false

    private lateinit var stage: FrameLayout
    private lateinit var surface: SurfaceView
    private lateinit var cover: ImageView
    private lateinit var back: GlassBox
    private lateinit var backGlyph: Glyph
    private lateinit var panel: GlassBox
    private lateinit var title: TextView
    private lateinit var sub: TextView
    private lateinit var segState: Segment
    private lateinit var segTarget: Segment
    private lateinit var applyBtn: ApplyButton
    private lateinit var note: TextView
    private lateinit var segAod: Segment
    private lateinit var aodLabel: TextView
    private lateinit var clockBox: LinearLayout
    private lateinit var clockText: TextView
    private lateinit var clockDate: TextView
    private var state = 0

    private val targets = intArrayOf(Applier.HOME, Applier.LOCK, Applier.BOTH)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_zoom_in, R.anim.oem_zoom_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_zoom_back_in, R.anim.oem_zoom_out)

        val id = intent.getStringExtra("component")
        val found = LiveRepo.load(this).firstOrNull { it.component.flattenToString() == id }
        if (found == null) {
            finish()
            return
        }
        wall = found

        val root = buildUi()
        setContentView(root)
        barsFor(true)

        // glass tone from the poster (a live scene has no still frame to measure)
        tone(wall.thumb(packageManager))

        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {}

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (hostStarted || width <= 0) return
                hostStarted = true
                host = LiveHost(this@LivePreviewActivity, surface, wall.component.packageName) { ok -> onLive(ok) }.also {
                    it.start(width, height)
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {}
        })
        enter()
    }

    private fun buildUi(): FrameLayout {
        val dark = Pal(true)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        stage = FrameLayout(this)
        // under the live picture: the poster, which the glass blurs (a live surface cannot be blurred)
        val blurSrc = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(wall.thumb(packageManager))
        }
        surface = SurfaceView(this)
        // on top until the live picture is ready, then it fades away
        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(wall.thumb(packageManager))
        }
        stage.addView(blurSrc, match())
        stage.addView(surface, match())
        stage.addView(cover, match())
        stage.setOnClickListener { togglePanel() }
        root.addView(stage, match())

        // preview aid: where the clock sits on Lock and on the two AOD kinds (the real clock is the ROM's)
        clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            alpha = 0f
            isClickable = false
        }
        val fmt = java.text.SimpleDateFormat("h:mm", java.util.Locale.getDefault())
        val dfmt = java.text.SimpleDateFormat("EEE, d MMM", java.util.Locale.getDefault())
        val now = java.util.Date()
        clockText = TextView(this).apply {
            text = fmt.format(now)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 84f)
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(10f, 0f, 2f, 0x66000000)
            includeFontPadding = false
        }
        clockDate = TextView(this).apply {
            text = dfmt.format(now)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(0xE6FFFFFF.toInt())
            setShadowLayer(8f, 0f, 2f, 0x66000000)
        }
        clockBox.addView(clockText)
        clockBox.addView(clockDate)
        root.addView(clockBox, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
        ))

        // back button
        back = GlassBox(this, 22, stage).apply {
            gravity = Gravity.CENTER
            setOnClickListener { finish() }
            pressScale()
        }
        backGlyph = Glyph(this, "back")
        back.addView(backGlyph, LinearLayout.LayoutParams(dp(24), dp(24)))
        back.onTone = { t -> backGlyph.setTint(Tone.text(t)) }
        root.addView(back, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.START).apply { setMargins(dp(14), dp(10), 0, 0) })

        // LIVE badge, top right
        val badge = LiveBadge(this)
        root.addView(badge, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END
        ).apply { setMargins(0, dp(20), dp(16), 0) })

        // bottom glass panel
        panel = GlassBox(this, 32, stage).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
            isClickable = true
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        title = TextView(this).apply {
            text = wall.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        sub = TextView(this).apply {
            text = listOfNotNull(wall.author, "Live wallpaper").joinToString("  ·  ")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1), 0, 0)
        }
        info.addView(title)
        info.addView(sub)
        header.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(10) })

        // which state to look at: Home / Lock / AOD (shown only when the live picture is running)
        segState = Segment(this, listOf("Home", "Lock", "AOD"), dark, false, Tone.track(0f)) { i ->
            state = i
            host?.setState(i)
            placeClock(true)
        }
        segState.select(0, false)
        segState.visibility = View.GONE
        header.addView(segState)
        panel.addView(header)

        note = TextView(this).apply {
            text = "Starting the live preview…"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(8), 0, 0)
        }
        panel.addView(note)

        // AOD comes in two kinds: Normal (OEM style, mostly black, clock on top) and Full screen (the whole artwork, dimmed)
        val aodRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        aodLabel = TextView(this).apply {
            text = "AOD style"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        aodRow.addView(aodLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        segAod = Segment(this, listOf("Normal", "Full screen"), dark, false, Tone.track(0f)) { i ->
            host?.setAodMode(i)
            // show it: jump to the AOD state
            if (segState.visibility == View.VISIBLE && segState.index != 2) segState.select(2, true)
            else placeClock(true)
        }
        segAod.select(LiveApply.aodMode(this), false)
        aodRow.addView(segAod)
        panel.addView(aodRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        segTarget = Segment(this, listOf("Home screen", "Lock screen", "Both"), dark, true, Tone.track(0f)) { i ->
            Prefs.of(this).edit().putInt("target", i).apply()
        }
        segTarget.select(Prefs.of(this).getInt("target", 2).coerceIn(0, 2), false)
        panel.addView(segTarget, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) })

        applyBtn = ApplyButton(this, dark.accent).apply { setOnClickListener { applyLive() } }
        panel.addView(applyBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { topMargin = dp(12) })

        panel.onTone = { t -> paintTone(t) }
        paintTone(0f)
        root.addView(panel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
        ).apply { setMargins(dp(14), 0, dp(14), dp(14)) })

        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            (panel.layoutParams as FrameLayout.LayoutParams).bottomMargin = b.bottom + dp(14)
            (back.layoutParams as FrameLayout.LayoutParams).topMargin = b.top + dp(10)
            (badge.layoutParams as FrameLayout.LayoutParams).topMargin = b.top + dp(20)
            (clockBox.layoutParams as FrameLayout.LayoutParams).topMargin = b.top
            clockBox.requestLayout()
            panel.requestLayout()
            back.requestLayout()
            badge.requestLayout()
            WindowInsets.CONSUMED
        }
        return root
    }

    private fun match() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private fun paintTone(t: Float) {
        title.setTextColor(Tone.text(t))
        sub.setTextColor(Tone.sub(t))
        note.setTextColor(Tone.sub(t))
        segState.applyColors(Tone.track(t), Tone.text(t))
        segAod.applyColors(Tone.track(t), Tone.text(t))
        aodLabel.setTextColor(Tone.text(t))
        segTarget.applyColors(Tone.track(t), Tone.text(t))
    }

    /** Light or dark glass + bar icons from the poster's brightness. */
    private fun tone(d: Drawable?) {
        if (d == null) return
        val bmp = Bitmap.createBitmap(108, 246, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 108, 246)
        d.draw(Canvas(bmp))
        val l = Luma.of(bmp)
        panel.toneTo(Luma.tone(l.bottom), false)
        back.toneTo(Luma.tone(l.topLeft), false)
        val st = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        val nv = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.decorView.windowInsetsController?.setSystemBarsAppearance(
            (if (l.top > 0.55f) st else 0) or (if (l.nav > 0.55f) nv else 0), st or nv
        )
    }

    /** Home: no clock. Lock: big clock at the top. Normal AOD: small and dim. Full-screen AOD: mid size, dimmed. */
    private fun placeClock(animate: Boolean) {
        val full = segAod.index == 1
        val a: Float
        val s: Float
        val y: Float
        when (state) {
            0 -> { a = 0f; s = 1f; y = dp(70).toFloat() }
            1 -> { a = 1f; s = 1f; y = dp(78).toFloat() }
            else -> if (full) { a = .85f; s = .78f; y = dp(96).toFloat() } else { a = .7f; s = .62f; y = dp(100).toFloat() }
        }
        clockBox.pivotX = clockBox.width / 2f
        clockBox.pivotY = 0f
        if (!animate) {
            clockBox.alpha = a; clockBox.scaleX = s; clockBox.scaleY = s; clockBox.translationY = y
            return
        }
        clockBox.animate().alpha(a).scaleX(s).scaleY(s).translationY(y).setDuration(420).setInterpolator(Motion.fluid).start()
    }

    private fun onLive(ok: Boolean) {
        if (isDestroyed) return
        if (ok) {
            cover.animate().alpha(0f).setDuration(450).setInterpolator(Motion.standard)
                .withEndAction { cover.visibility = View.GONE }.start()
            segState.visibility = View.VISIBLE
            note.text = "Playing live. Home, Lock and AOD are separate; AOD has two styles."
            host?.setAodMode(segAod.index)
        } else {
            surface.visibility = View.GONE
            note.text = "Live picture is not available here. The poster is shown."
        }
    }

    private fun enter() {
        panel.alpha = 0f
        panel.translationY = dp(56).toFloat()
        back.alpha = 0f
        panel.animate().alpha(1f).translationY(0f).setStartDelay(140).setDuration(560).setInterpolator(Motion.fluid).start()
        back.animate().alpha(1f).setStartDelay(140).setDuration(320).setInterpolator(Motion.standard).start()
    }

    private fun togglePanel() {
        panelShown = !panelShown
        if (panelShown) {
            panel.visibility = View.VISIBLE
            back.visibility = View.VISIBLE
            panel.animate().alpha(1f).translationY(0f).setStartDelay(0).setDuration(380).setInterpolator(Motion.fluid).start()
            back.animate().alpha(1f).setStartDelay(0).setDuration(260).setInterpolator(Motion.standard).start()
        } else {
            panel.animate().alpha(0f).translationY(dp(44).toFloat()).setStartDelay(0).setDuration(280).setInterpolator(Motion.standard)
                .withEndAction { if (!panelShown) panel.visibility = View.INVISIBLE }.start()
            back.animate().alpha(0f).setStartDelay(0).setDuration(220).setInterpolator(Motion.standard)
                .withEndAction { if (!panelShown) back.visibility = View.INVISIBLE }.start()
        }
    }

    // ------------------------------------------------------------------ apply

    private fun applyLive() {
        if (busy) return
        busy = true
        applyBtn.busy()
        val which = targets[segTarget.index]
        val app = applicationContext
        val comp = wall.component
        val aod = segAod.index
        val t0 = SystemClock.uptimeMillis()
        Thread {
            val ok = LiveApply.setDirect(app, comp, which)
            val aodSaved = LiveApply.setAodMode(app, aod)
            runOnUiThread {
                if (!aodSaved) Toast.makeText(app, "AOD style not saved: allow Modify system settings for this app", Toast.LENGTH_LONG).show()
                val wait = (700L - (SystemClock.uptimeMillis() - t0)).coerceAtLeast(0L)
                applyBtn.postDelayed({
                    busy = false
                    if (ok) {
                        applyBtn.finish(true)
                    } else {
                        // no platform key (test install): hand over to the system's own Set dialog
                        applyBtn.cancel()
                        if (!LiveApply.openSystem(this, comp)) {
                            Toast.makeText(this, "Could not open the live wallpaper dialog", Toast.LENGTH_SHORT).show()
                        }
                    }
                }, wait)
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        // back from the system's Set dialog
        if (LiveApply.consumePending(this)) {
            applyBtn.busy()
            applyBtn.postDelayed({ applyBtn.finish(true) }, 400)
        }
    }

    override fun onDestroy() {
        host?.stop()
        host = null
        super.onDestroy()
    }
}

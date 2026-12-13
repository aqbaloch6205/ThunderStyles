package com.thunder.styles

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.TransitionDrawable
import android.os.Bundle
import android.os.SystemClock
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.text.TextUtils
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Full-screen preview of a wallpaper.
 *
 * - Swipe left / right anywhere to move to the next / previous design (the new picture slides over the old one).
 * - Pick where it goes (Home screen / Lock screen / Both), then tap Apply: the button shows progress and a tick.
 * - The glass panel and the back button change between light and dark glass depending on the picture behind them.
 */
class PreviewActivity : Activity() {
    private lateinit var designs: List<Design>
    private var index = 0
    private var night = false
    private var busy = false
    private var panelShown = true
    /** A photo from the gallery (one picture, no Light / Dark, no Auto) instead of a ROM design. */
    private var custom = false
    private var galleryName: String? = null

    // views
    private lateinit var host: SwipeHost
    private lateinit var stage: FrameLayout
    private lateinit var base: ImageView
    private lateinit var inc: ImageView
    private lateinit var back: GlassBox
    private lateinit var backGlyph: Glyph
    private lateinit var panel: GlassBox
    private lateinit var info: LinearLayout
    private lateinit var title: TextView
    private lateinit var sub: TextView
    private lateinit var segTheme: Segment
    private lateinit var segTarget: Segment
    private lateinit var applyBtn: ApplyButton
    private lateinit var autoBox: LinearLayout
    private lateinit var autoBg: GradientDrawable
    private lateinit var autoTitle: TextView
    private lateinit var autoSub: TextView
    private lateinit var autoSwitch: OemSwitch

    // pager state
    private var incIndex = -1
    private var dragOff = 0f
    private var dragBase = 0f
    private var settle: ValueAnimator? = null

    // pictures
    private val fullCache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val decoder = Executors.newSingleThreadExecutor()
    private val pending = HashSet<String>()
    private val lumaCache = HashMap<String, Lumas>()

    private val targets = intArrayOf(Applier.HOME, Applier.LOCK, Applier.BOTH)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_zoom_in, R.anim.oem_zoom_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_zoom_back_in, R.anim.oem_zoom_out)

        val gallery = intent.getStringExtra("gallery")
        if (gallery != null) {
            val g = Recents.galleryDesign(this, gallery)
            if (g == null) {
                finish()
                return
            }
            custom = true
            galleryName = gallery
            designs = listOf(g)
            index = 0
            night = isNight(this)
        } else {
            val all = WallRepo.load()
            val start = all.indexOfFirst { it.id == intent.getStringExtra("id") }
            if (start < 0) {
                finish()
                return
            }
            designs = all
            index = start
            night = intent.getBooleanExtra("night", isNight(this))
        }

        val prefs = Prefs.of(this)
        buildUi(prefs.getInt("target", 2).coerceIn(0, 2))
        setContentView(host)
        barsFor(true)

        refresh()
        onPageSettled(animateText = false)
        enter()
    }

    // ------------------------------------------------------------------ UI

    private fun buildUi(targetIndex: Int) {
        val dark = Pal(true)
        host = SwipeHost(this).apply { setBackgroundColor(Color.BLACK) }

        stage = FrameLayout(this)
        base = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        inc = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; visibility = View.GONE }
        stage.addView(base, match())
        stage.addView(inc, match())
        stage.setOnClickListener { togglePanel() }
        host.addView(stage, match())

        // ---- back button: small glass circle ----
        back = GlassBox(this, 22, stage).apply {
            gravity = Gravity.CENTER
            setOnClickListener { finish() }
            pressScale()
        }
        backGlyph = Glyph(this, "back")
        back.addView(backGlyph, LinearLayout.LayoutParams(dp(24), dp(24)))
        back.onTone = { t -> backGlyph.setTint(Tone.text(t)) }
        host.addView(back, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.START).apply {
            setMargins(dp(14), dp(10), 0, 0)
        })

        // ---- bottom glass panel ----
        panel = GlassBox(this, 32, stage).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
            isClickable = true
        }

        // header: name + category on the left, Light / Dark on the right
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        title = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        sub = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1), 0, 0)
        }
        info.addView(title)
        info.addView(sub)
        header.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(10) })

        segTheme = Segment(this, listOf("Light", "Dark"), dark, false, Tone.track(0f)) { i ->
            night = i == 1
            incIndex = -1
            setImage(base, bitmapFor(index), 260)
            tickGlass(300)
            updateTone(true)
            prefetch()
        }
        segTheme.select(if (night) 1 else 0, false)
        header.addView(segTheme, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (custom) segTheme.visibility = View.GONE   // a photo has only one picture
        panel.addView(header)

        // where the picture goes
        segTarget = Segment(this, listOf("Home screen", "Lock screen", "Both"), dark, true, Tone.track(0f)) { i ->
            Prefs.of(this).edit().putInt("target", i).apply()
        }
        segTarget.select(targetIndex, false)
        panel.addView(segTarget, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) })

        // Apply
        applyBtn = ApplyButton(this, dark.accent).apply { setOnClickListener { applyWallpaper() } }
        panel.addView(applyBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { topMargin = dp(12) })

        // auto light / dark: its own frosted section inside the glass
        autoBg = GradientDrawable().apply { cornerRadius = dp(22).toFloat() }
        autoBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = autoBg
            setPadding(dp(16), dp(12), dp(14), dp(12))
        }
        val autoText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        autoTitle = TextView(this).apply {
            text = "Auto light / dark"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        autoSub = TextView(this).apply {
            text = "Light by day, Dark when the theme is dark"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(2), 0, 0)
        }
        autoText.addView(autoTitle)
        autoText.addView(autoSub)
        autoBox.addView(autoText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(12) })
        autoSwitch = OemSwitch(this, 0xFF30D158.toInt()).apply { onChange = { on -> setAuto(on) } }
        autoBox.addView(autoSwitch)
        panel.addView(autoBox, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })
        if (custom) autoBox.visibility = View.GONE   // Auto light / dark needs a Light and a Dark picture

        panel.onTone = { t -> paintTone(t) }
        paintTone(0f)
        host.addView(panel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
        ).apply { setMargins(dp(14), 0, dp(14), dp(14)) })

        host.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            (panel.layoutParams as FrameLayout.LayoutParams).bottomMargin = b.bottom + dp(14)
            (back.layoutParams as FrameLayout.LayoutParams).topMargin = b.top + dp(10)
            panel.requestLayout()
            back.requestLayout()
            WindowInsets.CONSUMED
        }

        host.listener = object : SwipeHost.Listener {
            override fun onDragStart() {
                settle?.cancel()
                dragBase = dragOff
            }

            override fun onDrag(dx: Float) = applyOffset(dragBase + dx)

            override fun onRelease(dx: Float, vx: Float) = release(vx)
        }
    }

    private fun match() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    /** Colours of everything on the panel follow the glass tone. */
    private fun paintTone(t: Float) {
        title.setTextColor(Tone.text(t))
        sub.setTextColor(Tone.sub(t))
        autoTitle.setTextColor(Tone.text(t))
        autoSub.setTextColor(Tone.sub(t))
        autoBg.setColor(Tone.section(t))
        autoSwitch.offTrack = Tone.switchOff(t)
        segTheme.applyColors(Tone.track(t), Tone.text(t))
        segTarget.applyColors(Tone.track(t), Tone.text(t))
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

    // ------------------------------------------------------------------ swipe pager

    private fun applyOffset(off: Float) {
        dragOff = off
        val w = stage.width.toFloat().coerceAtLeast(1f)
        val dir = if (off < 0f) 1 else if (off > 0f) -1 else 0   // finger to the left -> next design
        val ni = index + dir
        val has = dir != 0 && ni in designs.indices
        val f = (abs(off) / w).coerceIn(0f, 1f)
        if (has) {
            if (incIndex != ni) {
                incIndex = ni
                setImage(inc, bitmapFor(ni), 0)
            }
            inc.visibility = View.VISIBLE
            // the new picture slides over; the old one drifts slower, shrinks a little and dims
            inc.translationX = if (dir > 0) w + off else -w + off
            base.translationX = off * 0.3f
            val s = 1f - 0.06f * f
            base.scaleX = s
            base.scaleY = s
            base.alpha = 1f - 0.4f * f
        } else {
            // first / last design: the picture only squeezes a little (rubber band)
            incIndex = -1
            inc.visibility = View.GONE
            val rb = (abs(off) / w).coerceAtMost(1f)
            val s = 1f - 0.05f * (1f - 1f / (1f + rb * 3f))
            base.translationX = 0f
            base.scaleX = s
            base.scaleY = s
            base.alpha = 1f
        }
        // glass tone moves from this picture's tone to the next one's while swiping
        val cur = lumaFor(index)
        if (cur != null) {
            val nb = if (has) lumaFor(ni) else null
            val ff = if (has) f else 0f
            panel.toneTo(lerp(Luma.tone(cur.bottom), nb?.let { Luma.tone(it.bottom) } ?: Luma.tone(cur.bottom), ff), false)
            back.toneTo(lerp(Luma.tone(cur.topLeft), nb?.let { Luma.tone(it.topLeft) } ?: Luma.tone(cur.topLeft), ff), false)
        }
        panel.invalidate()
        back.invalidate()
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun release(vx: Float) {
        val w = stage.width.toFloat().coerceAtLeast(1f)
        val off = dragOff
        val dir = if (off < 0f) 1 else if (off > 0f) -1 else 0
        val has = dir != 0 && (index + dir) in designs.indices
        val fling = if (vx < -900f) 1 else if (vx > 900f) -1 else 0
        val commit = has && (fling == dir || (fling == 0 && abs(off) > w * 0.3f))
        val to = if (commit) (if (dir > 0) -w else w) else 0f
        if (commit) host.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
        settle?.cancel()
        settle = ValueAnimator.ofFloat(off, to).apply {
            duration = if (commit) 380 else 320
            interpolator = Motion.fluid
            addUpdateListener { applyOffset(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(a: Animator) { cancelled = true }
                override fun onAnimationEnd(a: Animator) {
                    if (cancelled) return
                    if (commit) commitPage(dir) else applyOffset(0f)
                }
            })
            start()
        }
    }

    private fun commitPage(dir: Int) {
        index += dir
        incIndex = -1
        dragOff = 0f
        base.translationX = 0f
        base.scaleX = 1f
        base.scaleY = 1f
        base.alpha = 1f
        setImage(base, bitmapFor(index), 0)
        inc.visibility = View.GONE
        onPageSettled(animateText = true)
        panel.invalidate()
        back.invalidate()
    }

    /** Texts, counter, auto switch and glass tone for the design that is now showing. */
    private fun onPageSettled(animateText: Boolean) {
        val d = designs[index]
        title.text = d.title
        sub.text = if (custom) "Gallery  ·  Your photo" else "${d.categoryTitle}  ·  ${index + 1} of ${designs.size}"
        val p = Prefs.of(this)
        autoSwitch.setChecked(p.getBoolean("auto_on", false) && p.getString("auto_id", null) == d.id, animate = animateText, notify = false)
        if (animateText) {
            info.alpha = 0f
            info.translationY = dp(6).toFloat()
            info.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(Motion.fluid).start()
        }
        updateTone(animateText)
        prefetch()
    }

    // ------------------------------------------------------------------ pictures

    private fun fileAt(i: Int): File? = designs.getOrNull(i)?.file(night)

    /** Best picture we have right now (full size, else the grid thumbnail); starts loading the full one. */
    private fun bitmapFor(i: Int): Bitmap? {
        val f = fileAt(i) ?: return null
        fullCache.get(f.path)?.let { return it }
        request(f)
        return Thumbs.get(f.path)
    }

    private fun request(f: File) {
        val p = f.path
        if (fullCache.get(p) != null || !pending.add(p)) return
        if (Thumbs.get(p) == null) Thumbs.load(f) { if (!isDestroyed) refresh() }
        try {
            decoder.execute {
                val bmp = try {
                    // ROM wallpapers decode 1:1; a big gallery photo is sampled down so it cannot run out of memory
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(p, bounds)
                    var step = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / step > 2600) step *= 2
                    BitmapFactory.decodeFile(p, BitmapFactory.Options().apply { inSampleSize = step })
                } catch (t: Throwable) { null }
                runOnUiThread {
                    pending.remove(p)
                    if (bmp != null && !isDestroyed) {
                        fullCache.put(p, bmp)
                        refresh()
                    }
                }
            }
        } catch (t: Throwable) {
            pending.remove(p)
        }
    }

    private fun prefetch() {
        fileAt(index - 1)?.let { request(it) }
        fileAt(index + 1)?.let { request(it) }
    }

    /** A better picture arrived (thumbnail or full size): swap it in softly. */
    private fun refresh() {
        if (isDestroyed) return
        val fade = if (abs(dragOff) < 1f && settle?.isRunning != true) 180L else 0L
        setImage(base, bitmapFor(index), fade)
        if (incIndex >= 0) setImage(inc, bitmapFor(incIndex), 0)
        if (fade > 0L) tickGlass(fade + 40)
        updateTone(true)
        panel.invalidate()
        back.invalidate()
    }

    private fun setImage(iv: ImageView, b: Bitmap?, fadeMs: Long) {
        if (b == null) return
        if (iv.tag === b) return
        iv.tag = b
        val old: Drawable? = iv.drawable
        if (fadeMs <= 0L || old == null) {
            iv.setImageBitmap(b)
            return
        }
        val from = (old as? TransitionDrawable)?.getDrawable(1) ?: old
        val td = TransitionDrawable(arrayOf(from, BitmapDrawable(resources, b)))
        td.isCrossFadeEnabled = true
        iv.setImageDrawable(td)
        td.startTransition(fadeMs.toInt())
    }

    /** The glass re-blurs only when it is redrawn: keep it redrawing while a picture cross-fades. */
    private fun tickGlass(ms: Long) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            addUpdateListener { panel.invalidate(); back.invalidate() }
            start()
        }
    }

    private fun lumaFor(i: Int): Lumas? {
        val f = fileAt(i) ?: return null
        val bmp = fullCache.get(f.path) ?: Thumbs.get(f.path) ?: return null
        return lumaCache.getOrPut(f.path) { Luma.of(bmp) }
    }

    /** Glass tone + system bar icons from the brightness of the picture behind them. */
    private fun updateTone(animate: Boolean) {
        if (dragOff != 0f) return
        val l = lumaFor(index) ?: return
        panel.toneTo(Luma.tone(l.bottom), animate)
        back.toneTo(Luma.tone(l.topLeft), animate)
        val st = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        val nv = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.decorView.windowInsetsController?.setSystemBarsAppearance(
            (if (l.top > 0.55f) st else 0) or (if (l.nav > 0.55f) nv else 0), st or nv
        )
    }

    // ------------------------------------------------------------------ apply

    private fun applyWallpaper() {
        if (busy) return
        val f = fileAt(index) ?: return
        val which = targets[segTarget.index]
        val d = designs[index]
        val photo = galleryName
        busy = true
        applyBtn.busy()
        val t0 = SystemClock.uptimeMillis()
        val app = applicationContext
        Thread {
            val ok = Applier.apply(app, f, which)
            if (ok) {
                if (photo != null) {
                    Recents.add(app, "g", photo)
                    // otherwise "Auto light / dark" would replace the picked photo
                    Prefs.of(app).edit().putBoolean("auto_on", false).apply()
                } else {
                    Recents.add(app, "d", d.id)
                }
            }
            runOnUiThread {
                // keep the spinner visible long enough to be read
                val wait = (700L - (SystemClock.uptimeMillis() - t0)).coerceAtLeast(0L)
                applyBtn.postDelayed({
                    busy = false
                    applyBtn.finish(ok)
                }, wait)
            }
        }.start()
    }

    private fun setAuto(on: Boolean) {
        val p = Prefs.of(this)
        if (!on) {
            p.edit().putBoolean("auto_on", false).apply()
            return
        }
        val d = designs[index]
        p.edit().putBoolean("auto_on", true).putString("auto_id", d.id).remove("auto_last").apply()
        val n = isNight(this)
        val f = d.file(n) ?: return
        val app = applicationContext
        Thread {
            if (Applier.apply(app, f, Applier.BOTH)) {
                p.edit().putBoolean("auto_last", n).apply()
                Recents.add(app, "d", d.id)
            }
        }.start()
    }

    override fun onDestroy() {
        settle?.cancel()
        decoder.shutdownNow()
        super.onDestroy()
    }
}

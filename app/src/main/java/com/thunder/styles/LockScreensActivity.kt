package com.thunder.styles

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.thunder.lock.data.source.ClockFaces
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.engine.ClockFaceView
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Saved lock screens: swipe between them (rubber band at the ends), tap one to use it, Customise or + to edit.
 * A screen is a Lock screen and a Home screen that share one wallpaper.
 */
class LockScreensActivity : Activity() {
    private data class Screen(val face: Int, val color: String?, val size: Int, val wall: String, val custom: String? = null)

    private inner class Card(var screen: Screen) {
        var corner = dp(36).toFloat()
        val root = FrameLayout(this@LockScreensActivity)
        val wall = ImageView(this@LockScreensActivity)
        val badge: TextView
        val home = FrameLayout(this@LockScreensActivity)
        val homeWall = ImageView(this@LockScreensActivity)
        var face: View? = null

        init {
            root.clipToOutline = true
            root.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, corner)
            }
            root.setBackgroundColor(0xFF1B1D26.toInt())
            wall.scaleType = ImageView.ScaleType.CENTER_CROP
            root.addView(wall, FrameLayout.LayoutParams(-1, -1))
            badge = text(13f, "✓  In use").apply {
                background = rounded(0xFF0A84FF.toInt(), 18)
                setPadding(dp(14), dp(7), dp(14), dp(7))
            }
            root.addView(badge, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(18) })
            // the Home screen of this screen: same wallpaper with the icon grid on it
            homeWall.scaleType = ImageView.ScaleType.CENTER_CROP
            home.contentDescription = "Home screen"
            home.clipToOutline = true
            home.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(12).toFloat())
            }
            home.setBackgroundColor(0xFF1B1D26.toInt())
            home.addView(homeWall, FrameLayout.LayoutParams(-1, -1))
            home.addView(HomeMock(this@LockScreensActivity), FrameLayout.LayoutParams(-1, -1))
            home.foreground = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setStroke(dp(2), Color.WHITE) }
            root.addView(home, FrameLayout.LayoutParams(cw / 4, ch / 4, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(14), dp(60)) })
        }
    }

    private lateinit var faces: List<ClockFace>
    private val screens = ArrayList<Screen>()
    private val cards = ArrayList<Card>()
    private lateinit var deck: FrameLayout
    private lateinit var caption: TextView
    private lateinit var remove: TextView
    private lateinit var plus: TextView
    private lateinit var customise: TextView
    private lateinit var chromeViews: List<View>
    private var active = 0
    private var pos = 0f
    private var editing = -1
    private var added = false
    private var ready = false
    private var busy = false
    private var pending: Int? = null
    private var motion: ValueAnimator? = null
    private var lastShown = -1

    private val cw get() = (resources.displayMetrics.widthPixels * SCALE).toInt()
    private val ch get() = (resources.displayMetrics.heightPixels * SCALE).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_zoom_in, R.anim.oem_zoom_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_zoom_back_in, R.anim.oem_zoom_out)
        faces = ClockFaces.presets(this)
        if (faces.isEmpty()) return finish()
        load()
        editing = savedInstanceState?.getInt("editing", -1) ?: -1
        added = savedInstanceState?.getBoolean("added") ?: false

        deck = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent) = true
        }
        deck.setOnTouchListener(Drag())
        deck.clipChildren = false
        deck.visibility = View.INVISIBLE
        caption = text(14f, "")
        remove = button("Delete", 0xFF2A2A2E.toInt()) { askRemove() }
        customise = button("Customise", 0xFF2A2A2E.toInt()) { edit(current(), false) }
        plus = button("+", 0xFF0A84FF.toInt()) { add() }
        chromeViews = listOf(caption, remove, customise, plus)
        chromeViews.forEach {
            it.alpha = 0f
            it.translationY = dp(14).toFloat()
        }

        // the window is black (theme): nothing of the phone's current wallpaper can show before the cards are ready
        // black even if the old manifest theme is still cached (APK replaced without a reboot)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.BLACK))
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.clipChildren = false
        root.addView(deck, FrameLayout.LayoutParams(-1, ch, Gravity.CENTER))
        root.addView(caption, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(56) })
        root.addView(remove, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { setMargins(dp(20), 0, 0, dp(36)) })
        root.addView(customise, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(36) })
        root.addView(plus, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(24), dp(36)) })
        // keep the buttons clear of the status and navigation bars
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            (caption.layoutParams as ViewGroup.MarginLayoutParams).topMargin = bars.top + dp(24)
            listOf(remove, customise, plus).forEach { (it.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin = bars.bottom + dp(24) }
            root.requestLayout()
            insets
        }
        setContentView(root)
        barsFor(true)
        prepare()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("editing", editing)
        out.putBoolean("added", added)
    }

    override fun onDestroy() {
        motion?.cancel()
        Handover.shown = null
        super.onDestroy()
    }

    /** Weather, calendar, steps (real when the feed has run, sample otherwise) so edited elements show something on the cards. */
    private val cardData by lazy { com.thunder.styles.edit.EditorData.build(this) }

    private fun current() = pos.roundToInt().coerceIn(0, screens.lastIndex)

    private fun prefsScreen() = Screen(
        (LockPrefs.int(this, PrefKeys.FACE_STYLE, ClockFaces.STYLE_BASE) - ClockFaces.STYLE_BASE).coerceIn(0, faces.lastIndex),
        LockPrefs.string(this, "editor_color"),
        LockPrefs.int(this, "editor_size", 100),
        LockPrefs.string(this, "editor_wall") ?: "",
        LockPrefs.string(this, "editor_custom")
    )

    private fun load() {
        try {
            val a = JSONArray(LockPrefs.string(this, "editor_screens") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                screens += Screen(o.getInt("face").coerceIn(0, faces.lastIndex), o.optString("color").ifEmpty { null }, o.optInt("size", 100), o.optString("wall"), o.optString("custom").ifEmpty { null })
            }
        } catch (e: JSONException) {
            screens.clear()
        }
        if (screens.isEmpty()) screens += prefsScreen()
        active = LockPrefs.int(this, "editor_active", 0).coerceIn(0, screens.lastIndex)
    }

    private fun store() {
        val a = JSONArray()
        // "home" mirrors "wall": both sides of a screen share one picture (old builds read it)
        screens.forEach { a.put(JSONObject().put("face", it.face).put("color", it.color ?: "").put("size", it.size).put("wall", it.wall).put("home", it.wall).put("custom", it.custom ?: "")) }
        LockPrefs.putString(this, "editor_screens", a.toString())
        LockPrefs.putInt(this, "editor_active", active)
    }

    private fun use(i: Int) {
        active = i
        val s = screens[i]
        writeScreen(this, faces[s.face], s.face, s.color, s.size, s.custom)
        LockPrefs.putString(this, "editor_wall", s.wall)
        WallApply.to(this, s.wall)
        store()
    }

    /** Everything slow (decoding wallpapers, saving the phone's current one for a screen without its own) happens off the UI thread; the page only appears once it can draw correctly. */
    private fun prepare() {
        val w = Pics.width(this)
        val app = applicationContext
        val paths = screens.map { it.wall }.filter { it.isNotEmpty() }.distinct()
        Thread {
            val snap = if (screens.any { it.wall.isEmpty() }) Pics.snapshot(app) else null
            (paths + listOfNotNull(snap)).forEach { Pics.fill(it, w) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (snap != null) {
                    for (i in screens.indices) if (screens[i].wall.isEmpty()) screens[i] = screens[i].copy(wall = snap)
                    LockPrefs.putString(this, "editor_wall", screens[active].wall)
                    store()
                }
                build()
                // Home must show the screen that is in use, whatever was set before
                WallApply.to(this, screens[active].wall)
                enter()
            }
        }.start()
    }

    private fun build() {
        deck.removeAllViews()
        cards.clear()
        screens.forEach { s -> cards += newCard(s) }
        attachFace(cards[active], false)
        place(active.toFloat())
        ready = true
    }

    private fun newCard(s: Screen): Card {
        val c = Card(s)
        paintWall(c)
        deck.addView(c.root, FrameLayout.LayoutParams(cw, ch, Gravity.CENTER))
        return c
    }

    private fun paintWall(c: Card) {
        val p = c.screen.wall
        if (p.isEmpty()) {
            c.wall.setImageDrawable(null)
            c.homeWall.setImageDrawable(null)
            return
        }
        Pics.load(p, Pics.width(this)) { b ->
            if (c.screen.wall == p) {
                c.wall.setImageBitmap(b)
                c.homeWall.setImageBitmap(b)
            }
        }
    }

    private fun attachFace(card: Card, fade: Boolean) {
        if (card.face != null) return
        val s = card.screen
        val dm = resources.displayMetrics
        val stageH = (dm.heightPixels * 0.55f).toInt()
        val clock = ClockFaceView(this, com.thunder.styles.edit.CustomScreen.face(s.custom) ?: styled(faces[s.face], s.color, s.size))
        clock.data = cardData
        clock.setLargeProgress(1f)
        val fit = LockscreenActivity.FitFace(this, stageH).apply {
            addView(clock)
            pivotX = 0f
            pivotY = 0f
            scaleX = SCALE
            scaleY = SCALE
        }
        card.root.addView(fit, 1, FrameLayout.LayoutParams(dm.widthPixels, stageH).apply { topMargin = dp(48) })
        card.face = fit
        if (fade) {
            fit.alpha = 0f
            fit.animate().alpha(1f).setDuration(240).setInterpolator(Motion.fluid).start()
        }
    }

    /** The other cards get their clocks one at a time when the UI is idle, so opening never waits for all of them. */
    private fun fillFaces() {
        Looper.myQueue().addIdleHandler {
            if (isDestroyed) return@addIdleHandler false
            val next = cards.firstOrNull { it.face == null } ?: return@addIdleHandler false
            attachFace(next, true)
            true
        }
    }

    /** Rebuilds one card after an edit; the other cards are untouched. */
    private fun refreshCard(c: Card) {
        c.face?.let { c.root.removeView(it) }
        c.face = null
        paintWall(c)
        attachFace(c, false)
    }

    private fun enter() {
        deck.visibility = View.VISIBLE
        deck.alpha = 0f
        deck.scaleX = 0.94f
        deck.scaleY = 0.94f
        deck.translationY = dp(28).toFloat()
        deck.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(560).setInterpolator(Motion.spring).start()
        chrome(1f, 90)
        if (editing in cards.indices) {
            // the page was recreated while the editor was open: the card stays full screen until the editor answers
            val c = cards[editing]
            c.root.bringToFront()
            grow(c, full())
            cards.forEach { if (it !== c) it.root.alpha = 0f }
            chrome(0f, 0)
            busy = true
        }
        pending?.let { finishEdit(it) }
        pending = null
        deck.postDelayed({ fillFaces() }, 420)
    }

    private fun place(p: Float) {
        pos = p
        val step = cw + dp(20)
        cards.forEachIndexed { i, card ->
            card.root.translationX = (i - p) * step
            val s = 1f - 0.08f * abs(i - p).coerceAtMost(1f)
            card.root.scaleX = s
            card.root.scaleY = s
            card.badge.visibility = if (i == active) View.VISIBLE else View.GONE
        }
        val i = current()
        if (i != lastShown || remove.text == "Confirm?") {
            lastShown = i
            caption.text = if (i == active) "Screen ${i + 1} of ${screens.size}  •  In use" else "Screen ${i + 1} of ${screens.size}  •  Tap to use"
            remove.text = "Delete"
            remove.visibility = if (screens.size > 1) View.VISIBLE else View.INVISIBLE
        }
    }

    /** Springs to a card; from a rubber band stretch it eases back instead of bouncing again. */
    private fun glide(to: Int, after: (() -> Unit)? = null) {
        motion?.cancel()
        val stretched = pos < 0f || pos > screens.lastIndex
        var cancelled = false
        motion = ValueAnimator.ofFloat(pos, to.toFloat()).apply {
            duration = if (stretched) 420 else 560
            interpolator = if (stretched) Motion.fluid else Motion.spring
            addUpdateListener { place(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(a: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(a: Animator) {
                    if (!cancelled) after?.invoke()
                }
            })
            start()
        }
    }

    private fun add() {
        if (busy) return
        val s = screens[current()]
        screens += s
        val c = newCard(s)
        cards += c
        attachFace(c, false)
        c.root.alpha = 0f
        c.root.animate().alpha(1f).setDuration(240).start()
        place(pos)
        glide(screens.lastIndex) { edit(screens.lastIndex, true) }
    }

    private fun edit(i: Int, isNew: Boolean) {
        if (busy || i !in cards.indices) return
        busy = true
        editing = i
        added = isNew
        val s = screens[i]
        // the editor works on the live settings, so load this screen into them
        writeScreen(this, faces[s.face], s.face, s.color, s.size, s.custom)
        LockPrefs.putString(this, "editor_wall", s.wall)
        motion?.cancel()
        place(i.toFloat())
        val c = cards[i]
        attachFace(c, false)
        cards.forEach { if (it !== c) it.root.animate().alpha(0f).setDuration(200).start() }
        c.root.bringToFront()
        chrome(0f, 0)
        ValueAnimator.ofFloat(1f, full()).apply {
            duration = 440
            interpolator = Motion.emphasized
            addUpdateListener { grow(c, it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    // the card's clock fades out only once the editor has drawn its own, so the clock never blinks
                    Handover.shown = { c.face?.animate()?.alpha(0f)?.setDuration(240)?.start() }
                    try {
                        startActivityForResult(Intent(this@LockScreensActivity, LockEditorActivity::class.java), 1)
                    } catch (e: ActivityNotFoundException) {
                        // package manager still has the old manifest (APK replaced without a reboot)
                        Handover.shown = null
                        Toast.makeText(this@LockScreensActivity, "Reboot once to finish the update", Toast.LENGTH_LONG).show()
                        finishEdit(RESULT_CANCELED)
                    }
                }
            })
            start()
        }
    }

    /** The card scale that covers the whole window. */
    private fun full(): Float {
        val root = deck.parent as View
        return maxOf(root.width / cw.toFloat(), root.height / ch.toFloat()).coerceAtLeast(1.01f)
    }

    /** One step of the card growing to the full screen (or shrinking back): corners and extras follow the scale. */
    private fun grow(c: Card, s: Float) {
        c.root.scaleX = s
        c.root.scaleY = s
        val t = ((full() - s) / (full() - 1f)).coerceIn(0f, 1f)
        c.corner = dp(36) * t
        c.root.invalidateOutline()
        c.badge.alpha = t * t
        c.home.alpha = t * t
    }

    private fun chrome(a: Float, delay: Long = 0) {
        chromeViews.forEachIndexed { n, v ->
            v.animate().alpha(a).translationY(if (a > 0f) 0f else dp(10).toFloat()).setStartDelay(if (a > 0f) delay + n * 40L else 0L)
                .setDuration(if (a > 0f) 320 else 180).setInterpolator(Motion.fluid).start()
        }
    }

    /** Coming back from the editor: the full screen springs back into its card. */
    private fun shrink(c: Card) {
        chrome(1f, 60)
        cards.forEach { if (it !== c) it.root.animate().alpha(1f).setDuration(320).setInterpolator(Motion.fluid).start() }
        ValueAnimator.ofFloat(full(), 1f).apply {
            duration = 620
            interpolator = Motion.spring
            addUpdateListener { grow(c, it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    grow(c, 1f)
                    busy = false
                }
            })
            start()
        }
    }

    @Deprecated("Activity result without AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!ready) {
            pending = resultCode
            return
        }
        finishEdit(resultCode)
    }

    private fun finishEdit(resultCode: Int) {
        if (screens.isEmpty()) return
        val i = editing.coerceIn(0, screens.lastIndex)
        editing = -1
        val card = cards.getOrNull(i) ?: return
        // the editor is fading out over this card: bring its clock back at once so the two cross-fade
        card.face?.apply {
            animate().cancel()
            alpha = 1f
        }
        if (resultCode == RESULT_OK) {
            screens[i] = prefsScreen()
            card.screen = screens[i]
            use(i)
            refreshCard(card)
            Pics.prune(this)
            added = false
            shrink(card)
            return
        }
        if (added) {
            added = false
            screens.removeAt(i)
            cards.removeAt(i)
            deck.removeView(card.root)
            use(active.coerceAtMost(screens.lastIndex))
            Pics.prune(this)
            lastShown = -1
            place(screens.lastIndex.toFloat())
            cards.forEach { it.root.animate().alpha(1f).setDuration(320).start() }
            chrome(1f, 60)
            busy = false
            return
        }
        use(active.coerceAtMost(screens.lastIndex))
        shrink(card)
    }

    private fun askRemove() {
        if (busy) return
        if (remove.text.toString() != "Confirm?") {
            remove.text = "Confirm?"
            return
        }
        val i = current()
        busy = true
        val gone = cards[i]
        gone.root.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).translationY(-dp(70).toFloat()).setDuration(260).setInterpolator(Motion.fluid)
            .withEndAction {
                screens.removeAt(i)
                cards.removeAt(i)
                deck.removeView(gone.root)
                if (active > i) active-- else if (active == i) active = active.coerceAtMost(screens.lastIndex)
                use(active)
                Pics.prune(this)
                lastShown = -1
                // the neighbour is already at the side: keep it there, then spring it to the middle
                val target = i.coerceAtMost(screens.lastIndex)
                place(if (i <= screens.lastIndex) i - 1f else i.toFloat())
                busy = false
                glide(target)
            }.start()
    }

    private inner class Drag : View.OnTouchListener {
        private var x = 0f
        private var from = 0f
        private var moved = false
        private var tracker: VelocityTracker? = null
        private val slop = ViewConfiguration.get(this@LockScreensActivity).scaledTouchSlop

        /** Past the first or last card the finger moves the card less and less, like iOS. */
        private fun band(p: Float): Float {
            val last = screens.lastIndex.toFloat()
            return when {
                p < 0f -> -rubber(-p)
                p > last -> last + rubber(p - last)
                else -> p
            }
        }

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            if (busy || !ready) return true
            val step = (cw + dp(20)).toFloat()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    motion?.cancel()
                    x = e.rawX
                    from = pos
                    moved = false
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().apply { addMovement(e) }
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(e)
                    if (abs(e.rawX - x) > slop) moved = true
                    val before = current()
                    place(band(from - (e.rawX - x) / step))
                    if (current() != before) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.computeCurrentVelocity(1000)
                    val vx = tracker?.xVelocity ?: 0f
                    tracker?.recycle()
                    tracker = null
                    if (!moved && e.actionMasked == MotionEvent.ACTION_UP) {
                        v.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        use(current())
                        place(current().toFloat())
                        cards[current()].badge.apply {
                            scaleX = 0.4f
                            scaleY = 0.4f
                            animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f)).setDuration(360).start()
                        }
                    } else {
                        // where the card would coast to at this speed, but never more than one card per swipe
                        val start = from.roundToInt()
                        val coast = pos + (-vx / step) * 0.2f
                        glide(coast.roundToInt().coerceIn(start - 1, start + 1).coerceIn(0, screens.lastIndex))
                    }
                }
            }
            return true
        }
    }

    private fun text(sp: Float, value: String) = TextView(this).apply {
        text = value
        textSize = sp
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }

    private fun button(value: String, fill: Int, onTap: () -> Unit) = text(16f, value).apply {
        background = rounded(fill, 24)
        setPadding(dp(22), dp(13), dp(22), dp(13))
        setOnClickListener { onTap() }
        pressScale()
    }

    private companion object {
        const val SCALE = 0.68f
    }
}

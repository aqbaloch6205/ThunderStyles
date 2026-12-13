package com.thunder.styles

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import com.thunder.lock.data.source.ClockFaces
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.engine.ClockFaceView
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/** Saved lock screens: swipe between them, tap one to use it, Customise or + to edit. */
class LockScreensActivity : Activity() {
    private data class Screen(val face: Int, val color: String?, val size: Int, val wall: String, val home: String)

    private lateinit var faces: List<ClockFace>
    private val screens = ArrayList<Screen>()
    private val cards = ArrayList<FrameLayout>()
    private lateinit var deck: FrameLayout
    private lateinit var mask: View
    private lateinit var caption: TextView
    private lateinit var remove: TextView
    private lateinit var plus: TextView
    private lateinit var customise: TextView
    private var active = 0
    private var pos = 0f
    private var editing = -1
    private var added = false
    private var motion: ValueAnimator? = null

    private val cw get() = (resources.displayMetrics.widthPixels * SCALE).toInt()
    private val ch get() = (resources.displayMetrics.heightPixels * SCALE).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        faces = ClockFaces.presets(this)
        if (faces.isEmpty()) return finish()
        load()
        editing = savedInstanceState?.getInt("editing", -1) ?: -1
        added = savedInstanceState?.getBoolean("added") ?: false

        // black everywhere except the cards, which look through to the wallpaper
        mask = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
            private val path = Path()
            override fun onDraw(c: Canvas) {
                path.reset()
                path.fillType = Path.FillType.EVEN_ODD
                path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
                cards.filter { it.visibility == View.VISIBLE }.forEach {
                    val w = cw * it.scaleX
                    val h = ch * it.scaleY
                    val x = deck.left + it.left + it.translationX + (cw - w) / 2
                    val y = deck.top + it.top + (ch - h) / 2
                    path.addRoundRect(x, y, x + w, y + h, radius(it), radius(it), Path.Direction.CW)
                }
                c.drawPath(path, paint)
            }
        }
        deck = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent) = true
        }
        deck.setOnTouchListener(Drag())
        deck.clipChildren = false
        caption = text(14f, "")
        remove = button("Delete", 0xFF2A2A2E.toInt()) { askRemove() }
        customise = button("Customise", 0xFF2A2A2E.toInt()) { edit(current(), false) }
        plus = button("+", 0xFF0A84FF.toInt()) { add() }

        val root = FrameLayout(this)
        root.clipChildren = false
        root.addView(mask, FrameLayout.LayoutParams(-1, -1))
        root.addView(deck, FrameLayout.LayoutParams(-1, ch, Gravity.CENTER))
        root.addView(caption, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(56) })
        root.addView(remove, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { setMargins(dp(20), 0, 0, dp(36)) })
        root.addView(customise, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(36) })
        root.addView(plus, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(24), dp(36)) })
        setContentView(root)
        barsFor(true)
        rebuild(active)
        deck.alpha = 0f
        deck.animate().alpha(1f).setDuration(280).start()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("editing", editing)
        out.putBoolean("added", added)
    }

    private fun current() = pos.roundToInt().coerceIn(0, screens.lastIndex)

    private fun prefsScreen() = Screen(
        (LockPrefs.int(this, PrefKeys.FACE_STYLE, ClockFaces.STYLE_BASE) - ClockFaces.STYLE_BASE).coerceIn(0, faces.lastIndex),
        LockPrefs.string(this, "editor_color"),
        LockPrefs.int(this, "editor_size", 100),
        LockPrefs.string(this, "editor_wall") ?: "",
        LockPrefs.string(this, "editor_home") ?: "",
    )

    private fun load() {
        try {
            val a = JSONArray(LockPrefs.string(this, "editor_screens") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                screens += Screen(o.getInt("face").coerceIn(0, faces.lastIndex), o.optString("color").ifEmpty { null }, o.optInt("size", 100), o.optString("wall"), o.optString("home"))
            }
        } catch (e: org.json.JSONException) {
            screens.clear()
        }
        if (screens.isEmpty()) screens += prefsScreen()
        active = LockPrefs.int(this, "editor_active", 0).coerceIn(0, screens.lastIndex)
    }

    private fun store() {
        val a = JSONArray()
        screens.forEach { a.put(JSONObject().put("face", it.face).put("color", it.color ?: "").put("size", it.size).put("wall", it.wall).put("home", it.home)) }
        LockPrefs.putString(this, "editor_screens", a.toString())
        LockPrefs.putInt(this, "editor_active", active)
    }

    private fun use(i: Int) {
        active = i
        writeScreen(this, faces[screens[i].face], screens[i].face, screens[i].color, screens[i].size)
        LockPrefs.putString(this, "editor_wall", screens[i].wall)
        LockPrefs.putString(this, "editor_home", screens[i].home)
        applyWall(this, screens[i].wall, screens[i].home)
        store()
    }

    private fun rebuild(at: Int) {
        deck.removeAllViews()
        cards.clear()
        val dm = resources.displayMetrics
        screens.forEach { s ->
            val clock = ClockFaceView(this, styled(faces[s.face], s.color, s.size))
            clock.setLargeProgress(1f)
            val stageH = (dm.heightPixels * 0.55f).toInt()
            val full = LockscreenActivity.FitFace(this, stageH).apply {
                addView(clock)
                pivotX = 0f
                pivotY = 0f
                scaleX = SCALE
                scaleY = SCALE
            }
            val card = FrameLayout(this)
            card.clipToOutline = true
            card.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(36).toFloat())
            }
            if (s.wall.isNotEmpty()) card.addView(android.widget.ImageView(this).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                setImageBitmap(picture(s.wall, cw))
            }, FrameLayout.LayoutParams(-1, -1))
            card.addView(full, FrameLayout.LayoutParams(dm.widthPixels, stageH).apply { topMargin = dp(48) })
            card.addView(text(13f, "✓  In use").apply {
                background = rounded(0xFF0A84FF.toInt(), 18)
                setPadding(dp(14), dp(7), dp(14), dp(7))
                tag = "badge"
            }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(18) })
            if (s.home.isNotEmpty()) card.addView(android.widget.ImageView(this).apply {
                contentDescription = "Home screen wallpaper"
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                setImageBitmap(picture(s.home, cw / 3))
                background = rounded(Color.WHITE, 12)
                clipToOutline = true
                setPadding(dp(2), dp(2), dp(2), dp(2))
                tag = "home"
            }, FrameLayout.LayoutParams(cw / 4, ch / 4, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(14), dp(60)) })
            cards += card
            deck.addView(card, FrameLayout.LayoutParams(cw, ch, Gravity.CENTER))
        }
        place(at.toFloat())
        deck.post { mask.invalidate() }
    }

    private fun place(p: Float) {
        pos = p
        val step = cw + dp(20)
        cards.forEachIndexed { i, card ->
            card.translationX = (i - p) * step
            val s = 1f - 0.08f * abs(i - p).coerceAtMost(1f)
            card.scaleX = s
            card.scaleY = s
        }
        val i = current()
        cards.forEachIndexed { n, card -> card.findViewWithTag<View>("badge").visibility = if (n == active) View.VISIBLE else View.GONE }
        caption.text = if (i == active) "Screen ${i + 1} of ${screens.size}  •  In use" else "Screen ${i + 1} of ${screens.size}  •  Tap to use"
        remove.text = "Delete"
        remove.visibility = if (screens.size > 1) View.VISIBLE else View.INVISIBLE
        mask.invalidate()
    }

    private fun glide(to: Int) {
        motion?.cancel()
        motion = ValueAnimator.ofFloat(pos, to.toFloat()).apply {
            duration = 320
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { place(it.animatedValue as Float) }
            start()
        }
    }

    private fun add() {
        screens += screens[current()]
        rebuild(screens.lastIndex)
        edit(screens.lastIndex, true)
    }

    private fun edit(i: Int, isNew: Boolean) {
        editing = i
        added = isNew
        // the editor works on the live settings, so load this screen into them
        writeScreen(this, faces[screens[i].face], screens[i].face, screens[i].color, screens[i].size)
        LockPrefs.putString(this, "editor_wall", screens[i].wall)
        LockPrefs.putString(this, "editor_home", screens[i].home)
        place(i.toFloat())
        cards.forEachIndexed { n, card -> if (n != i) card.visibility = View.INVISIBLE }
        cards[i].findViewWithTag<View>("home")?.visibility = View.GONE
        cards[i].findViewWithTag<View>("badge").visibility = View.GONE
        cards[i].bringToFront()
        chrome(0f)
        ValueAnimator.ofFloat(1f, full()).apply {
            duration = 340
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { grow(i, it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) {
                    startActivityForResult(Intent(this@LockScreensActivity, LockEditorActivity::class.java), 1)
                    // once the editor has drawn, clear the card so "Default" shows the real wallpaper through
                    deck.postDelayed({ cards.getOrNull(i)?.alpha = 0f }, 700)
                }
            })
            start()
        }
    }

    /** The card scale that covers the whole window. */
    private fun full() = maxOf(mask.width / cw.toFloat(), mask.height / ch.toFloat()).coerceAtLeast(1.01f)

    private fun radius(card: View) = dp(36) * ((full() - card.scaleX) / (full() - 1f)).coerceIn(0f, 1f)

    private fun grow(i: Int, s: Float) {
        cards[i].scaleX = s
        cards[i].scaleY = s
        // the card's clock hands over to the editor's while the card grows
        cards[i].getChildAt(if (screens[i].wall.isEmpty()) 0 else 1).alpha = ((full() - s) / (full() - 1f)).coerceIn(0f, 1f)
        mask.invalidate()
    }

    private fun chrome(a: Float) = listOf<View>(caption, remove, plus, customise).forEach { it.animate().alpha(a).setDuration(220).start() }

    /** Coming back from the editor: the full screen shrinks into its card again. */
    private fun shrink(i: Int) {
        chrome(1f)
        ValueAnimator.ofFloat(full(), 1f).apply {
            duration = 420
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener { grow(i, it.animatedValue as Float) }
            start()
        }
    }

    @Deprecated("Activity result without AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val i = editing.coerceIn(0, screens.lastIndex)
        editing = -1
        if (resultCode == RESULT_OK) {
            screens[i] = prefsScreen()
            use(i)
            rebuild(i)
            shrink(i)
        } else {
            if (added) screens.removeAt(i)
            use(active.coerceAtMost(screens.lastIndex))
            rebuild(i.coerceAtMost(screens.lastIndex))
            shrink(current())
        }
    }

    private fun askRemove() {
        if (remove.text.toString() != "Confirm?") {
            remove.text = "Confirm?"
            return
        }
        val i = current()
        screens.removeAt(i)
        if (active > i) active--
        active = active.coerceAtMost(screens.lastIndex)
        use(active)
        rebuild(i.coerceAtMost(screens.lastIndex))
    }

    private inner class Drag : View.OnTouchListener {
        private var x = 0f
        private var from = 0f
        private var at = 0L
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val step = (cw + dp(20)).toFloat()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    motion?.cancel()
                    x = e.rawX
                    from = pos
                    at = e.eventTime
                }
                MotionEvent.ACTION_MOVE -> place((from - (e.rawX - x) / step).coerceIn(-0.2f, screens.lastIndex + 0.2f))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = e.rawX - x
                    if (abs(dx) < dp(8) && e.actionMasked == MotionEvent.ACTION_UP) {
                        use(current())
                        place(pos.roundToInt().toFloat())
                        cards[current()].findViewWithTag<View>("badge").apply {
                            scaleX = 0.4f
                            scaleY = 0.4f
                            animate().scaleX(1f).scaleY(1f).setInterpolator(android.view.animation.OvershootInterpolator(3f)).setDuration(360).start()
                        }
                    } else {
                        val flick = abs(dx) > dp(40) && e.eventTime - at < 250
                        val to = if (flick) from.roundToInt() + (if (dx < 0) 1 else -1) else current()
                        glide(to.coerceIn(0, screens.lastIndex))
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

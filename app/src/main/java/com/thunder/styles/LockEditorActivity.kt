package com.thunder.styles

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.thunder.lock.data.mapper.ClockFaceJsonMapper
import com.thunder.lock.data.source.ClockFaces
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.editor.FaceEditor
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.domain.model.EditScope
import com.thunder.lock.engine.ClockFaceView
import kotlin.math.abs

/** Full screen lock editor: swipe for faces, pick a colour and size. Nothing is saved until Done. */
class LockEditorActivity : Activity() {
    private lateinit var faces: List<ClockFace>
    /** previous, current, next: built ahead so a swipe only moves views, never builds them. */
    private val pages = ArrayList<FrameLayout>()
    private lateinit var scrim: View
    private lateinit var sizeBox: View
    private lateinit var seek: SeekBar
    private val tabs = ArrayList<TextView>()
    private var large = 1f
    private var aod = 0f
    private var mode = 0
    private var motion: ValueAnimator? = null
    private var slide = 0f
    private lateinit var name: TextView
    private val dots = ArrayList<View>()
    private var index = 0
    private var color: String? = null
    private var size = 100

    private val colors = listOf(null, "#FFFFFF", "#BFE3FF", "#C7B8FF", "#FFD27A", "#A8F0C6", "#FF9EB5", "#FF7A59", "#111318")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        faces = ClockFaces.presets(this)
        if (faces.isEmpty()) return finish()
        index = (LockPrefs.int(this, PrefKeys.FACE_STYLE, ClockFaces.STYLE_BASE) - ClockFaces.STYLE_BASE).coerceIn(0, faces.lastIndex)
        color = savedInstanceState?.getString(KEY_COLOR) ?: LockPrefs.string(this, KEY_COLOR)
        size = savedInstanceState?.getInt(KEY_SIZE) ?: LockPrefs.int(this, KEY_SIZE, 100)
        index = savedInstanceState?.getInt(KEY_INDEX) ?: index

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        val bar = FrameLayout(this).apply { setPadding(dp(16), dp(10), dp(16), dp(10)) }
        bar.addView(pill("Cancel", 0x80000000.toInt()) { finish() }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START))
        bar.addView(pill("Done", 0xFF4C6FFF.toInt()) { save() }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END))
        bar.addView(pill("All styles", 0x80000000.toInt()) {
            startActivity(android.content.Intent(this, LockscreenActivity::class.java))
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL))
        root.addView(bar)

        val stageH = (resources.displayMetrics.heightPixels * 0.55f).toInt()
        val stage = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent) = true
        }
        repeat(3) { i ->
            val page = FrameLayout(this)
            val clock = ClockFaceView(this, faces[Math.floorMod(index + i - 1, faces.size)])
            page.addView(LockscreenActivity.FitFace(this, stageH).apply { addView(clock) }, FrameLayout.LayoutParams(MATCH, stageH))
            pages += page
            stage.addView(page, FrameLayout.LayoutParams(MATCH, stageH))
        }
        stage.setOnTouchListener(Swipe())
        root.addView(stage, LinearLayout.LayoutParams(MATCH, 0, 1f))

        name = label(15f).apply { typeface = Typeface.DEFAULT_BOLD; setShadowLayer(8f, 0f, 1f, Color.BLACK); setPadding(0, dp(10), 0, dp(6)) }
        root.addView(name)

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xFF1C1D24.toInt()); cornerRadius = dp(28).toFloat() }
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val states = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(12)) }
        listOf("Large", "Small", "Always-on").forEachIndexed { i, title ->
            val tab = pill(title, 0) { show(i) }
            tabs += tab
            states.addView(tab, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        sheet.addView(states)
        val row = LinearLayout(this)
        colors.forEach { c ->
            val dot = View(this).apply {
                contentDescription = c ?: "Original colours"
                setOnClickListener { color = c; apply() }
                pressScale()
            }
            dots += dot
            row.addView(dot, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(10) })
        }
        sheet.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        val sizes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sizeBox = sizes
        sizes.addView(label(12f).apply { text = "Clock size"; setPadding(0, dp(12), 0, dp(4)) })
        sizes.addView(SeekBar(this).apply {
            seek = this
            min = 70
            max = 130
            progress = size
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                private var from = 100
                // while dragging only scale on the GPU; rebuild the face once, on release
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    if (!user) return
                    size = p
                    val v = clock(1)
                    v.pivotX = v.width / 2f
                    v.pivotY = 0f
                    v.scaleX = p / from.toFloat()
                    v.scaleY = v.scaleX
                }
                override fun onStartTrackingTouch(s: SeekBar) { from = size }
                override fun onStopTrackingTouch(s: SeekBar) {
                    clock(1).scaleX = 1f
                    clock(1).scaleY = 1f
                    apply()
                }
            })
        })
        sheet.addView(sizes)
        root.addView(sheet, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(12), dp(4), dp(12), dp(10)) })
        scrim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f }
        setContentView(FrameLayout(this).apply {
            addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        })
        apply()
        paintTabs()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt(KEY_INDEX, index)
        out.putString(KEY_COLOR, color)
        out.putInt(KEY_SIZE, size)
    }

    // a face may have been picked in "All styles"
    override fun onRestart() {
        super.onRestart()
        index = (LockPrefs.int(this, PrefKeys.FACE_STYLE, ClockFaces.STYLE_BASE) - ClockFaces.STYLE_BASE).coerceIn(0, faces.lastIndex)
        color = LockPrefs.string(this, KEY_COLOR)
        size = LockPrefs.int(this, KEY_SIZE, 100)
        seek.progress = size
        apply()
    }

    private fun edited(at: Int = index): ClockFace {
        var face = faces[at]
        color?.let { c ->
            val ids = face.layers.map { it.id }
            face = FaceEditor.writeColor(face, ids, EditScope.LARGE, c)
            face = FaceEditor.writeColor(face, ids, EditScope.SMALL, c)
        }
        if (size != 100) face = FaceEditor.scaleGroup(face, { true }, true, size / 100f)
        return face
    }

    private fun clock(page: Int) = (pages[page].getChildAt(0) as android.view.ViewGroup).getChildAt(0) as ClockFaceView

    private fun load(page: Int) {
        clock(page).face = edited(Math.floorMod(index + page - 1, faces.size))
        clock(page).setLargeProgress(large)
        clock(page).setAodProgress(aod)
        pages[page].getChildAt(0).requestLayout()
    }

    private fun apply() {
        repeat(3) { load(it) }
        place(0f)
        name.text = "${faces[index].name}  (${index + 1} of ${faces.size})"
        dots.forEachIndexed { i, dot ->
            val c = colors[i]
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                if (c == null) colors = intArrayOf(0xFF7FB2FF.toInt(), 0xFFC78BFF.toInt(), 0xFFFF9E7A.toInt())
                else setColor(Color.parseColor(c))
                val on = c == this@LockEditorActivity.color
                setStroke(dp(if (on) 3 else 1), if (on) Color.WHITE else 0x55FFFFFF)
            }
        }
    }

    private fun place(dx: Float) {
        slide = dx
        val w = resources.displayMetrics.widthPixels.toFloat()
        pages.forEachIndexed { i, p ->
            p.translationX = (i - 1) * w + dx
            p.alpha = (1f - abs(p.translationX) / w * 0.6f).coerceIn(0f, 1f)
        }
    }

    /** Morphs the clock between Large, Small and Always-on, like the lock screen does. */
    private fun show(to: Int) {
        mode = to
        paintTabs()
        motion?.cancel()
        val l0 = large
        val a0 = aod
        val l1 = if (to == 1) 0f else 1f
        val a1 = if (to == 2) 1f else 0f
        motion = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 450
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                val t = it.animatedValue as Float
                large = l0 + (l1 - l0) * t
                aod = a0 + (a1 - a0) * t
                scrim.alpha = aod
                clock(1).setLargeProgress(large)
                clock(1).setAodProgress(aod)
            }
            start()
        }
        // the neighbours are off screen: give them the end state directly
        listOf(0, 2).forEach { clock(it).setLargeProgress(l1); clock(it).setAodProgress(a1) }
    }

    private fun paintTabs() {
        tabs.forEachIndexed { i, t -> t.background = rounded(if (i == mode) 0xFF4C6FFF.toInt() else 0x22FFFFFF, 20) }
        sizeBox.visibility = if (mode == 0) View.VISIBLE else View.INVISIBLE
    }

    /** The finger drags the faces; on release they settle and only the far page is rebuilt. */
    private inner class Swipe : View.OnTouchListener {
        private var downX = 0f
        private var tracker: VelocityTracker? = null

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    motion?.end()
                    downX = e.rawX - slide
                    tracker = VelocityTracker.obtain().apply { addMovement(e) }
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(e)
                    place(e.rawX - downX)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.computeCurrentVelocity(1000)
                    val vx = tracker?.xVelocity ?: 0f
                    tracker?.recycle()
                    tracker = null
                    val dx = e.rawX - downX
                    val by = if (abs(dx) > v.width / 3 || abs(vx) > dp(600)) (if (dx < 0) 1 else -1) else 0
                    if (by != 0) turn(by, dx)
                    settle()
                }
            }
            return true
        }
    }

    /** Recycles the page that left the screen as the new neighbour, keeping everything where the finger left it. */
    private fun turn(by: Int, dx: Float) {
        index = Math.floorMod(index + by, faces.size)
        val moved = pages.removeAt(if (by > 0) 0 else 2)
        pages.add(if (by > 0) 2 else 0, moved)
        load(if (by > 0) 2 else 0)
        place(dx + by * resources.displayMetrics.widthPixels)
        name.text = "${faces[index].name}  (${index + 1} of ${faces.size})"
    }

    private fun settle() {
        val from = slide
        motion?.end()
        motion = ValueAnimator.ofFloat(from, 0f).apply {
            duration = 280
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { place(it.animatedValue as Float) }
            start()
        }
    }

    private fun save() {
        LockPrefs.putInt(this, PrefKeys.FACE_STYLE, ClockFaces.styleOf(index))
        LockPrefs.putBool(this, PrefKeys.CLOCK_ENABLED, true)
        LockPrefs.putInt(this, KEY_SIZE, size)
        color?.let { LockPrefs.putString(this, KEY_COLOR, it) } ?: LockPrefs.remove(this, KEY_COLOR)
        if (color == null && size == 100) LockPrefs.remove(this, PrefKeys.FACE_JSON)
        else LockPrefs.putString(this, PrefKeys.FACE_JSON, ClockFaceJsonMapper.toJson(edited()))
        finish()
    }

    private fun label(sp: Float) = TextView(this).apply {
        textSize = sp
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }

    private fun pill(title: String, fill: Int, onTap: () -> Unit) = label(14f).apply {
        text = title
        background = rounded(fill, 20)
        setPadding(dp(18), dp(9), dp(18), dp(9))
        setOnClickListener { onTap() }
        pressScale()
    }

    private companion object {
        const val KEY_COLOR = "editor_color"
        const val KEY_SIZE = "editor_size"
        const val KEY_INDEX = "editor_index"
        const val MATCH = -1
        const val WRAP = -2
    }
}

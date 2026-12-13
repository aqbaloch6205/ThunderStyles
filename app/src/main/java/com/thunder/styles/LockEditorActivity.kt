package com.thunder.styles

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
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
    private lateinit var view: ClockFaceView
    private lateinit var fit: View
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
            setBackgroundColor(Color.BLACK)
            fitsSystemWindows = true
        }
        val bar = FrameLayout(this).apply { setPadding(dp(16), dp(10), dp(16), dp(10)) }
        bar.addView(pill("Cancel", 0x33FFFFFF) { finish() }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START))
        bar.addView(pill("Done", 0xFF4C6FFF.toInt()) { save() }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END))
        root.addView(bar)

        val stageH = (resources.displayMetrics.heightPixels * 0.52f).toInt()
        view = ClockFaceView(this, faces[index])
        view.setLargeProgress(1f)
        view.setAodProgress(0f)
        fit = LockscreenActivity.FitFace(this, stageH).apply { addView(view) }
        val swipe = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vx) < abs(vy)) return false
                step(if (vx < 0) 1 else -1)
                return true
            }
        })
        val stage = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF1B2447.toInt(), 0xFF3A2A5C.toInt(), 0xFF101524.toInt()))
                .apply { cornerRadius = dp(32).toFloat(); setStroke(dp(1), 0x55FFFFFF) }
            setOnTouchListener { _, e -> swipe.onTouchEvent(e) }
            addView(fit, FrameLayout.LayoutParams(MATCH, stageH, Gravity.CENTER))
        }
        root.addView(stage, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { leftMargin = dp(28); rightMargin = dp(28) })

        name = label(15f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(10), 0, dp(6)) }
        root.addView(name)

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xFF1C1D24.toInt()); cornerRadius = dp(28).toFloat() }
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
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
        sheet.addView(label(12f).apply { text = "Clock size"; setPadding(0, dp(12), 0, dp(4)) })
        sheet.addView(SeekBar(this).apply {
            min = 70
            max = 130
            progress = size
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user) { size = p; apply() } }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        })
        root.addView(sheet, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(12), dp(4), dp(12), dp(10)) })
        setContentView(root)
        apply()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt(KEY_INDEX, index)
        out.putString(KEY_COLOR, color)
        out.putInt(KEY_SIZE, size)
    }

    private fun edited(): ClockFace {
        var face = faces[index]
        color?.let { c ->
            val ids = face.layers.map { it.id }
            face = FaceEditor.writeColor(face, ids, EditScope.LARGE, c)
            face = FaceEditor.writeColor(face, ids, EditScope.SMALL, c)
        }
        if (size != 100) face = FaceEditor.scaleGroup(face, { true }, true, size / 100f)
        return face
    }

    private fun apply() {
        view.face = edited()
        fit.requestLayout()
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

    private fun step(by: Int) {
        index = Math.floorMod(index + by, faces.size)
        apply()
        view.translationX = by * dp(80).toFloat()
        view.alpha = 0f
        view.animate().translationX(0f).alpha(1f).setDuration(220).start()
    }

    private fun save() {
        LockPrefs.putInt(this, PrefKeys.FACE_STYLE, ClockFaces.styleOf(index))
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

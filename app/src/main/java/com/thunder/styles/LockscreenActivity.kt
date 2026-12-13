package com.thunder.styles

import android.app.Activity
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.thunder.lock.data.source.ClockFaces
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.engine.ClockFaceView

/**
 * "Lock screen": picks the clock face the lock screen engine (in SystemUI) draws. A tap on a face saves it to the
 * engine's settings (see [LockPrefs]); SystemUI follows live. The big preview and every tile are drawn by the same
 * [ClockFaceView] the lock screen uses.
 */
class LockscreenActivity : Activity() {
    private lateinit var pal: Pal
    private var night = false

    private class Tile(val index: Int, val frame: GradientDrawable, val box: FrameLayout)

    private lateinit var faces: List<ClockFace>
    private val tiles = ArrayList<Tile>()
    private val views = ArrayList<ClockFaceView>()
    private val handler = Handler(Looper.getMainLooper())
    private var selected = 0
    private var state = STATE_LARGE
    private lateinit var big: ClockFaceView
    private lateinit var bigName: TextView
    private val pills = ArrayList<TextView>()
    private lateinit var master: OemSwitch
    private lateinit var holder: View
    private var preview: View? = null
    private val sections = ArrayList<Pair<String, View>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_page_in, R.anim.oem_page_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_page_back_in, R.anim.oem_page_out)

        night = isNight(this)
        pal = Pal(night)
        faces = ClockFaces.presets(this)
        selected = (LockPrefs.int(this, PrefKeys.FACE_STYLE, ClockFaces.STYLE_BASE) - ClockFaces.STYLE_BASE)
            .coerceIn(0, (faces.size - 1).coerceAtLeast(0))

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
            background = FrostDrawable(this@LockscreenActivity, night, 22)
            setOnClickListener { finish() }
            pressScale()
            addView(Glyph(this@LockscreenActivity, "back", pal.text), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(TextView(this).apply {
            text = "All styles"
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
        holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        (holder as LinearLayout).apply {
            addView(facesSection())
            val options = optionsCard()
            sections += "Settings" to options
            addView(options, gap())
        }
        col.addView(holder)
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(col)
        }
        // preview and category chips stay on screen; only the faces and settings scroll
        preview = previewCard().also {
            content.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(16); rightMargin = dp(16)
            })
        }
        content.addView(chipRow(scroll))
        content.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        barsFor(night)
        showSelection(false)
        holder.alpha = if (master.checked) 1f else 0.38f
        preview?.alpha = holder.alpha
    }

    // the editor may have changed the face
    override fun onRestart() {
        super.onRestart()
        selected = (LockPrefs.int(this, PrefKeys.FACE_STYLE, ClockFaces.STYLE_BASE) - ClockFaces.STYLE_BASE)
            .coerceIn(0, (faces.size - 1).coerceAtLeast(0))
        showSelection(false)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ---- building blocks --------------------------------------------------------------------------------------------

    private fun offTrack(): Int = if (night) 0x66FFFFFF else 0x40000000

    private fun newCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = FrostDrawable(this@LockscreenActivity, night, 28)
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

    private fun switchRow(parent: LinearLayout, title: String, sub: String, key: String, def: Boolean): OemSwitch {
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
        val sw = OemSwitch(this, 0xFF30D158.toInt())
        sw.offTrack = offTrack()
        sw.setChecked(LockPrefs.bool(this, key, def), false, false)
        sw.onChange = { on -> LockPrefs.putBool(this, key, on) }
        row.addView(sw)
        parent.addView(row)
        return sw
    }

    // ---- sections ---------------------------------------------------------------------------------------------------

    private fun masterCard(): View {
        val card = newCard()
        master = switchRow(card, "Thunder lock screen", "Draw the clock below instead of the stock one", PrefKeys.CLOCK_ENABLED, PrefKeys.DEFAULT_CLOCK_ENABLED)
        card.setPadding(0, dp(8), 0, dp(8))
        val inner = master.onChange
        master.onChange = { on ->
            inner?.invoke(on)
            val a = if (on) 1f else 0.38f
            if (::holder.isInitialized) holder.animate().alpha(a).setDuration(260).start()
            preview?.animate()?.alpha(a)?.setDuration(260)?.start()
        }
        return card
    }

    private fun previewCard(): View {
        if (faces.isEmpty()) return View(this)
        val card = newCard()
        // about a third of the screen, so faces stay visible below it on any phone
        val stageH = (resources.displayMetrics.heightPixels * 0.29f).toInt().coerceIn(dp(160), dp(290))

        val stage = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF1B2447.toInt(), 0xFF3A2A5C.toInt(), 0xFF101524.toInt()))
                .apply { cornerRadius = dp(22).toFloat() }
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(22).toFloat())
            }
        }
        big = faceView(faces.getOrNull(selected))
        stage.setOnClickListener { finish() }
        stage.addView(FitFace(this, stageH - dp(24)).apply { addView(big) }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, stageH - dp(24), Gravity.CENTER))
        card.addView(stage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, stageH).apply {
            leftMargin = dp(10); rightMargin = dp(10); topMargin = dp(10)
        })

        bigName = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(8), dp(20), dp(2))
        }
        card.addView(bigName)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(10))
        }
        listOf("Large clock", "Small clock", "Always-on").forEachIndexed { i, label ->
            val pill = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { setState(i) }
                pressScale()
            }
            pills += pill
            row.addView(pill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(4); rightMargin = dp(4)
            })
        }
        card.addView(row)
        paintPills()
        return card
    }

    private fun chipRow(scroll: ScrollView): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }
        sections.forEach { (name, target) ->
            row.addView(TextView(this).apply {
                text = name.replaceFirstChar { it.uppercase() }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(pal.text)
                background = rounded(pal.chip, 18)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener {
                    val r = Rect()
                    target.getDrawingRect(r)
                    scroll.offsetDescendantRectToMyCoords(target, r)
                    scroll.smoothScrollTo(0, r.top)
                }
                pressScale()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun optionsCard(): View {
        val card = newCard()
        heading(card, "Behaviour", "How the clock acts on the lock screen")
        switchRow(card, "Burn-in protection", "Moves the clock a little on Always-on", PrefKeys.BURN_IN, PrefKeys.DEFAULT_BURN_IN)
        switchRow(card, "Dynamic clock", "Shrinks to the small clock when notifications arrive", PrefKeys.DYNAMIC_CLOCK, PrefKeys.DEFAULT_DYNAMIC_CLOCK)
        switchRow(card, "Instant reveal", "Show the clock at once when the screen wakes", PrefKeys.INSTANT_REVEAL, PrefKeys.DEFAULT_INSTANT_REVEAL)
        card.setPadding(0, 0, 0, dp(8))
        return card
    }

    private fun facesSection(): View {
        val section = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (faces.isEmpty()) {
            section.addView(TextView(this).apply {
                text = "No clock faces found in the app."
                setTextColor(pal.sub)
                setPadding(dp(4), dp(8), 0, 0)
            })
            return section
        }
        val groups = LinkedHashMap<String, MutableList<Int>>()
        faces.forEachIndexed { i, f -> groups.getOrPut(f.category.ifBlank { "Faces" }) { ArrayList() }.add(i) }
        var delay = 0L
        groups.forEach { (category, list) ->
            section.addView(TextView(this).apply {
                sections += category to this
                text = category.replaceFirstChar { it.uppercase() }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(pal.sub)
                setPadding(dp(4), dp(12), 0, dp(8))
            })
            var k = 0
            while (k < list.size) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (c in 0..2) {
                    val idx = list.getOrNull(k + c)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (c > 0) leftMargin = dp(8)
                        bottomMargin = dp(12)
                    }
                    if (idx == null) row.addView(View(this), lp) else row.addView(tile(idx, delay.also { delay += 40 }), lp)
                }
                section.addView(row)
                k += 3
            }
        }
        return section
    }

    private fun tile(index: Int, delay: Long): View {
        val frame = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(0x00000000)
        }
        val box = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF1B2447.toInt(), 0xFF3A2A5C.toInt(), 0xFF101524.toInt()))
                .apply { cornerRadius = dp(22).toFloat() }
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(22).toFloat())
            }
            foreground = frame
            setOnClickListener { select(index) }
            pressScale()
        }
        tiles += Tile(index, frame, box)
        // faces are drawn a few at a time so the page opens at once
        handler.postDelayed({
            if (isDestroyed) return@postDelayed
            val v = faceView(faces[index])
            box.addView(FitFace(this, dp(130)).apply { addView(v) }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130)))
        }, delay)

        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130)))
        wrap.addView(TextView(this).apply {
            text = faces[index].name
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.text)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(6), 0, 0)
        })
        return wrap
    }

    // ---- behaviour --------------------------------------------------------------------------------------------------

    private fun faceView(face: ClockFace?): ClockFaceView {
        val view = ClockFaceView(this, face ?: faces.first())
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        applyState(view)
        views += view
        return view
    }

    private fun applyState(view: ClockFaceView) {
        when (state) {
            STATE_LARGE -> { view.setLargeProgress(1f); view.setAodProgress(0f) }
            STATE_SMALL -> { view.setLargeProgress(0f); view.setAodProgress(0f) }
            else -> { view.setLargeProgress(1f); view.setAodProgress(1f) }
        }
    }

    private fun setState(s: Int) {
        if (state == s) return
        state = s
        views.forEach { applyState(it) }
        paintPills()
    }

    private fun paintPills() {
        pills.forEachIndexed { i, pill ->
            val on = i == state
            pill.background = rounded(if (on) pal.accent else pal.chip, 20)
            pill.setTextColor(if (on) 0xFFFFFFFF.toInt() else pal.text)
        }
    }

    private fun select(index: Int) {
        if (index == selected) return
        selected = index
        LockPrefs.putInt(this, PrefKeys.FACE_STYLE, ClockFaces.styleOf(index))
        LockPrefs.remove(this, PrefKeys.FACE_JSON)
        showSelection(true)
    }

    private fun showSelection(animate: Boolean) {
        val preset = faces.getOrNull(selected) ?: return
        val face = LockPrefs.string(this, PrefKeys.FACE_JSON)?.let { com.thunder.lock.data.mapper.ClockFaceJsonMapper.fromJson(it) } ?: preset
        if (::big.isInitialized && big.face != face) big.face = face
        if (::bigName.isInitialized) bigName.text = preset.name
        tiles.forEach {
            it.frame.setStroke(if (it.index == selected) dp(3) else 0, pal.accent)
            if (animate && it.index == selected) it.box.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90)
                .withEndAction { it.box.animate().scaleX(1f).scaleY(1f).setDuration(160).start() }.start()
        }
    }

    internal class FitFace(ctx: android.content.Context, private val fixedHeight: Int) : ViewGroup(ctx) {
        /** Width the lock screen gives the clock; 0 means fit it into this box. */
        var lockWidth = 0
            set(v) { if (field != v) { field = v; requestLayout() } }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val width = MeasureSpec.getSize(widthSpec)
            val child = getChildAt(0)
            child.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (lockWidth > 0) child.measure(MeasureSpec.makeMeasureSpec(lockWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            val natural = child.measuredHeight
            if (lockWidth == 0 && natural > fixedHeight && natural > 0) {
                val fitted = (width.toFloat() * fixedHeight / natural).toInt().coerceAtLeast(1)
                child.measure(MeasureSpec.makeMeasureSpec(fitted, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            }
            setMeasuredDimension(width, fixedHeight)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val child = getChildAt(0)
            val left = (r - l - child.measuredWidth) / 2
            val top = ((b - t - child.measuredHeight) / 2).coerceAtLeast(0)
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    private companion object {
        const val STATE_LARGE = 0
        const val STATE_SMALL = 1
    }
}

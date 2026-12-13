package com.thunder.styles

import android.animation.ValueAnimator
import android.app.Activity
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.content.res.ColorStateList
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
import com.thunder.lock.data.source.ClockFaces
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.engine.ClockFaceView
import kotlin.math.abs

/** Full screen lock editor: swipe for faces, pick a colour and size. Nothing is saved until Done. */
class LockEditorActivity : Activity() {
    private lateinit var faces: List<ClockFace>
    /** previous, current, next: built ahead so a swipe only moves views, never builds them. */
    private val pages = ArrayList<FrameLayout>()
    private lateinit var scrim: View
    private lateinit var seek: SeekBar
    private val tabs = ArrayList<TextView>()
    private val panelTabs = ArrayList<TextView>()
    private val panels = ArrayList<View>()
    private var panel = 0
    private var light = false
    private val glass = ArrayList<Pair<View, Int>>()
    private val blurs = HashMap<View, Drawable>()
    private val texts = ArrayList<TextView>()
    private lateinit var strip: HorizontalScrollView
    private lateinit var dock: android.view.ViewGroup
    private var hidden = false
    private val cells = ArrayList<FrameLayout>()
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
    private var wall = ""
    private var home = ""
    private var forHome = false
    private val targets = ArrayList<TextView>()
    private lateinit var stageView: View
    private lateinit var backdrop: android.widget.ImageView
    private val wallCells = ArrayList<Pair<String, View>>()
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()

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
        wall = savedInstanceState?.getString("wall") ?: LockPrefs.string(this, "editor_wall") ?: ""
        home = savedInstanceState?.getString("home") ?: LockPrefs.string(this, "editor_home") ?: ""
        // drawn over the screens page (translucent window), so there is no black frame between them
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, android.R.anim.fade_out)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        val bar = FrameLayout(this).apply { setPadding(dp(16), dp(10), dp(16), dp(10)) }
        val hints = WallpaperManager.getInstance(this).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.colorHints ?: 0
        light = hints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        val cancel = pill("Cancel", 0) { finish() }
        glass += cancel to 20
        texts += cancel
        bar.addView(cancel, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START))
        bar.addView(pill("Done", 0xFF4C6FFF.toInt()) { save() }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END))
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
        stageView = stage
        root.addView(stage, LinearLayout.LayoutParams(MATCH, 0, 1f))

        name = label(15f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(10)) }
        texts += name
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        glass += sheet to 30
        dock = sheet
        sheet.translationY = dp(360).toFloat()
        sheet.animate().translationY(0f).setStartDelay(80).setDuration(380).setInterpolator(DecelerateInterpolator(2f)).start()
        sheet.addView(name)
        sheet.addView(segments(listOf("Large", "Small", "Always-on"), tabs) { show(it) })

        // styles: only the tiles on screen hold a clock, so 86 faces stay smooth
        val cellRow = LinearLayout(this)
        faces.indices.forEach { i ->
            val cell = FrameLayout(this).apply {
                contentDescription = faces[i].name
                setOnClickListener { index = i; apply() }
            }
            cells += cell
            cellRow.addView(cell, LinearLayout.LayoutParams(dp(70), dp(92)).apply { rightMargin = dp(8) })
        }
        strip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(cellRow)
            setOnScrollChangeListener { _, _, _, _, _ -> fill() }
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
        val swatches = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
        seek = SeekBar(this).apply {
            min = 70
            max = 130
            progress = size
            progressTintList = ColorStateList.valueOf(ACCENT)
            thumbTintList = ColorStateList.valueOf(ACCENT)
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
        }
        // one panel at a time: the sheet is only as tall as what it shows
        listOf<View>(strip, swatches, seek, wallPanel()).forEach {
            panels += it
            sheet.addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(12); bottomMargin = dp(10) })
        }
        sheet.addView(segments(listOf("Style", "Colour", "Size", "Wall"), panelTabs) { panel = it
            android.transition.TransitionManager.beginDelayedTransition(dock)
            if (panel != 3 && forHome) {
                forHome = false
                pickWall(wall)
            }
            paintTabs()
        })
        root.addView(sheet, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(12), dp(4), dp(12), dp(10)) })
        scrim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f }
        backdrop = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }
        setContentView(FrameLayout(this).apply {
            addView(backdrop, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        })
        apply()
        paintTabs()
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(240).start()
        pickWall(wall)
        window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        root.post { paintTabs(); strip.scrollTo((index - 1) * dp(78), 0); fill() }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt(KEY_INDEX, index)
        out.putString("wall", wall)
        out.putString("home", home)
        out.putString(KEY_COLOR, color)
        out.putInt(KEY_SIZE, size)
    }

    private fun segments(titles: List<String>, into: ArrayList<TextView>, onPick: (Int) -> Unit): View {
        val row = LinearLayout(this)
        titles.forEachIndexed { i, title ->
            val tab = pill(title, 0) { onPick(i) }
            into += tab
            row.addView(tab, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        return row
    }

    private fun fill() {
        val step = dp(78)
        val first = strip.scrollX / step - 1
        val shown = first..first + strip.width / step + 2
        cells.forEachIndexed { i, cell ->
            if (i in shown && cell.childCount == 0) {
                val v = ClockFaceView(this, faces[i])
                v.setLargeProgress(1f)
                cell.addView(LockscreenActivity.FitFace(this, dp(92)).apply { addView(v) })
            } else if (i !in shown && cell.childCount > 0) cell.removeAllViews()
        }
    }

    /** Live blur of what is behind the window (system apps); a tinted pane where that is not available. */
    private fun frost(v: View, radius: Int, dark: Boolean) {
        val tint = if (dark) 0x80101218.toInt() else 0x8CFFFFFF.toInt()
        val edge = GradientDrawable().apply { cornerRadius = dp(radius).toFloat(); setStroke(dp(1), 0x59FFFFFF) }
        val blur = try {
            val d = blurs[v] ?: v.rootSurfaceControl?.let { r -> r.javaClass.getMethod("createBackgroundBlurDrawable").invoke(r) as Drawable }
            d?.also {
                blurs[v] = it
                val int = Int::class.javaPrimitiveType
                it.javaClass.getMethod("setBlurRadius", int).invoke(it, dp(30))
                it.javaClass.getMethod("setCornerRadius", Float::class.javaPrimitiveType).invoke(it, dp(radius).toFloat())
                it.javaClass.getMethod("setColor", int).invoke(it, tint)
            }
        } catch (e: Exception) {
            null
        }
        if (blur == null || !windowManager.isCrossWindowBlurEnabled) edge.setColor((tint and 0x00FFFFFF) or 0xD0000000.toInt())
        v.background = if (blur != null && windowManager.isCrossWindowBlurEnabled) LayerDrawable(arrayOf(blur, edge)) else edge
    }

    private fun wallPanel(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(segments(listOf("Lock screen", "Home screen"), targets) {
            forHome = it == 1
            paintTabs()
            pickWall(if (forHome) home else wall)
        })
        box.addView(wallStrip(), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        return box
    }

    /** "Gallery", "Home" (no own picture), then the ROM designs. */
    private fun wallStrip(): View {
        val row = LinearLayout(this)
        fun cell(title: String, path: String?, onTap: () -> Unit) {
            val box = FrameLayout(this).apply {
                background = rounded(0xCC232844.toInt(), 16)
                clipToOutline = true
                setOnClickListener { onTap() }
                pressScale()
            }
            val image = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }
            box.addView(image, FrameLayout.LayoutParams(MATCH, MATCH))
            box.addView(label(11f).apply { text = title; setShadowLayer(6f, 0f, 1f, Color.BLACK) }, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            row.addView(box, LinearLayout.LayoutParams(dp(70), dp(92)).apply { rightMargin = dp(8) })
            if (path != null) wallCells += path to box
            if (!path.isNullOrEmpty()) io.execute {
                val bitmap = picture(path, dp(140))
                runOnUiThread { image.setImageBitmap(bitmap) }
            }
        }
        cell("+ Gallery", null) { startActivityForResult(android.content.Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*"), 2) }
        cell("Default", "") { pickWall("") }
        val night = isNight(this)
        WallRepo.load().forEach { design ->
            design.file(night)?.let { f -> cell(design.label ?: design.name, f.path) { pickWall(f.path) } }
        }
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }

    private fun pickWall(path: String) {
        if (forHome) home = path else wall = path
        wallCells.forEach { (p, box) ->
            box.background = rounded(0xCC232844.toInt(), 16)
            box.foreground = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); if (p == path) setStroke(dp(3), ACCENT) }
        }
        io.execute {
            val bitmap = if (path.isEmpty()) null else picture(path, resources.displayMetrics.widthPixels)
            runOnUiThread {
                backdrop.alpha = 0f
                backdrop.setImageBitmap(bitmap)
                backdrop.animate().alpha(1f).setDuration(320).start()
            }
        }
    }

    @Deprecated("Activity result without AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        val uri = data?.data
        if (requestCode != 2 || resultCode != RESULT_OK || uri == null) return
        io.execute {
            val out = java.io.File(filesDir, "screens/${System.currentTimeMillis()}.img")
            out.parentFile?.mkdirs()
            try {
                contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
                runOnUiThread { pickWall(out.path) }
            } catch (e: java.io.IOException) {
                out.delete()
            }
        }
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }

    private fun edited(at: Int = index): ClockFace = styled(faces[at], color, size)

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
        mark()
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
        val dark = !light || mode == 2
        val ink = if (dark) Color.WHITE else 0xFF14161C.toInt()
        glass.forEach { (v, r) -> frost(v, r, dark) }
        texts.forEach { it.setTextColor(ink) }
        listOf(tabs to mode, panelTabs to panel, targets to if (forHome) 1 else 0).forEach { (list, on) ->
            list.forEachIndexed { i, t ->
                t.background = rounded(if (i == on) ACCENT else 0x00000000, 20)
                t.setTextColor(if (i == on) Color.WHITE else ink)
            }
        }
        // on the Home target show the Home picture alone, without the lock clock
        stageView.visibility = if (forHome && panel == 3) View.INVISIBLE else View.VISIBLE
        panels.forEachIndexed { i, v -> v.visibility = if (i == panel) View.VISIBLE else View.GONE }
        seek.isEnabled = mode == 0
        seek.alpha = if (mode == 0) 1f else 0.35f
        barsFor(dark)
        if (panel == 0) strip.post { fill() }
    }

    private fun mark() {
        name.text = faces[index].name
        cells.forEachIndexed { i, c ->
            c.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xCC232844.toInt())
                if (i == index) setStroke(dp(3), ACCENT)
            }
        }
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
                    else if (abs(dx) < dp(8) && e.actionMasked == MotionEvent.ACTION_UP) {
                        hidden = !hidden
                        dock.animate().setStartDelay(0).translationY(if (hidden) dock.height + dp(20).toFloat() else 0f).setDuration(300).start()
                    }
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
        mark()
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
        writeScreen(this, faces[index], index, color, size)
        LockPrefs.putString(this, "editor_wall", wall)
        LockPrefs.putString(this, "editor_home", home)
        setResult(RESULT_OK)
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
        val ACCENT = 0xFF4C6FFF.toInt()
        const val KEY_COLOR = "editor_color"
        const val KEY_SIZE = "editor_size"
        const val KEY_INDEX = "editor_index"
        const val MATCH = -1
        const val WRAP = -2
    }
}

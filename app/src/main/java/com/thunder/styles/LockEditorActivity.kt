package com.thunder.styles

import android.animation.ValueAnimator
import android.app.Activity
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.thunder.lock.data.source.ClockFaces
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.domain.editor.ItemGroups
import com.thunder.lock.domain.model.EditScope
import com.thunder.lock.domain.model.FaceData
import com.thunder.lock.domain.model.ItemBounds
import com.thunder.lock.engine.ClockFaceView
import com.thunder.styles.edit.CustomScreen
import com.thunder.styles.edit.EditOverlay
import com.thunder.styles.edit.EditPanel
import com.thunder.styles.edit.EditSession
import com.thunder.styles.edit.EditorData
import com.thunder.styles.edit.ElementCatalog
import com.thunder.styles.edit.ElementPicker
import com.thunder.styles.feed.FontStore
import com.thunder.styles.feed.ImageStore
import kotlin.math.abs

/**
 * Full screen lock editor: swipe for faces, pick a colour, size and wallpaper. Nothing is saved until Done.
 * A screen has a Lock side and a Home side; the wallpaper picked here is used on both.
 */
class LockEditorActivity : Activity() {
    private lateinit var faces: List<ClockFace>

    /** previous, current, next: built ahead so a swipe only moves views, never builds them. */
    private val pages = ArrayList<FrameLayout>()
    private lateinit var scrim: View
    private lateinit var seek: SeekBar
    private val tabs = ArrayList<TextView>()
    private val panelTabs = ArrayList<TextView>()
    private val targets = ArrayList<TextView>()
    private val panels = ArrayList<View>()
    private var panel = 0
    private var lastPanel = 0
    private var light = false
    private var onHome = false
    private val glass = ArrayList<Pair<View, Int>>()
    private val blurs = HashMap<View, Drawable>()
    private val texts = ArrayList<TextView>()
    private lateinit var strip: HorizontalScrollView
    private lateinit var dock: android.view.ViewGroup
    private lateinit var lockBar: View
    private lateinit var editBar: View
    private val barIcons = ArrayList<BarIcon>()
    private var showGuides = true
    private var guidesButton: ImageView? = null
    private var fullscreenButton: ImageView? = null
    private var undoButton: View? = null
    private var redoButton: View? = null
    private lateinit var modeRow: View
    private lateinit var tabRow: View
    private lateinit var homeMock: HomeMock
    private lateinit var bar: View
    private var hidden = false
    private val cells = ArrayList<FrameLayout>()
    private var large = 1f
    private var aod = 0f
    private var mode = 0
    private var morph: ValueAnimator? = null
    private var settleAnim: ValueAnimator? = null
    private var slide = 0f
    private lateinit var name: TextView
    private val dots = ArrayList<View>()
    private var index = 0
    private var color: String? = null
    private var size = 100
    private var wall = ""
    private lateinit var stageView: View
    private lateinit var backdrop: ImageView
    private lateinit var fader: ImageView
    private lateinit var wallRow: LinearLayout
    private val wallCells = ArrayList<Pair<String, View>>()
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val flushRun = Runnable { flush() }

    // ---- element editing (the "Edit" tab) ----
    private lateinit var session: EditSession
    private lateinit var editPanel: EditPanel
    private lateinit var overlay: EditOverlay
    private lateinit var faceData: FaceData
    private var selectedKey: String? = null
    private var baseOf: Triple<Int, String?, Int>? = null
    private var groupMode = false
    private val groupKeys = ArrayList<String>()
    private var dragKey: String? = null
    private var dragStart: EditSession.Snap? = null
    private var dragFace: ClockFace? = null
    private var dragLast: ClockFace? = null
    private var dragBounds: ItemBounds? = null
    private var dragOthers: List<ItemBounds> = emptyList()
    private var dragX = 0f
    private var dragY = 0f
    private var dragMoved = false

    private val scope: EditScope
        get() = when (mode) {
            1 -> EditScope.SMALL
            2 -> EditScope.AOD
            else -> EditScope.LARGE
        }

    private val host = object : EditPanel.Host {
        override val session: EditSession get() = this@LockEditorActivity.session
        override val scope: EditScope get() = this@LockEditorActivity.scope
        override val selected: String? get() = selectedKey
        override val grouping: Boolean get() = groupMode
        override val groupCount: Int get() = groupKeys.size
        override fun edited() = afterEdit()
        override fun preview(face: ClockFace) {
            clock(1).editFace(face)
            syncOverlay()
        }
        override fun add() = showAdd()
        override fun pickFont() {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_FONT)
        }
        override fun weatherSettings() = startActivity(Intent(this@LockEditorActivity, WeatherSettingsActivity::class.java))
        override fun toggleGrouping() {
            groupMode = !groupMode
            groupKeys.clear()
            if (groupMode) selectedKey = null
            afterEdit()
        }
        override fun doGroup() {
            val key = session.group(groupKeys.toList())
            groupMode = false
            groupKeys.clear()
            if (key == null) toast("Pick two or more elements") else selectedKey = key
            afterEdit()
        }
        override fun doUngroup() {
            val key = selectedKey ?: return
            if (session.ungroup(key)) selectedKey = null else toast("Not a group")
            afterEdit()
        }
        override fun pick(key: String) {
            selectedKey = key
            editPanel.refresh()
            syncOverlay()
        }

        override fun doRemove() {
            val key = selectedKey ?: return
            if (!session.remove(key)) {
                toast("The last element stays")
                return
            }
            selectedKey = null
            afterEdit()
        }
        override fun order(steps: Int) {
            val key = selectedKey ?: return
            session.order(key, steps)
            afterEdit()
        }
        override fun undo() {
            if (session.undo()) afterEdit()
        }
        override fun redo() {
            if (session.redo()) afterEdit()
        }
        override fun reset() {
            android.app.AlertDialog.Builder(this@LockEditorActivity)
                .setTitle("Reset this face?")
                .setMessage("All your changes to this face are removed.")
                .setPositiveButton("Reset") { _, _ ->
                    session.reset(styled(faces[index], color, size))
                    selectedKey = null
                    groupMode = false
                    groupKeys.clear()
                    afterEdit()
                }
                .setNegativeButton("Keep", null)
                .show()
        }
    }

    private val colors = listOf(null, "#FFFFFF", "#BFE3FF", "#C7B8FF", "#FFD27A", "#A8F0C6", "#FF9EB5", "#FF7A59", "#111318")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        faces = ClockFaces.presets(this)
        if (faces.isEmpty()) return finish()
        index = (LockPrefs.int(this, PrefKeys.FACE_STYLE, ClockFaces.STYLE_BASE) - ClockFaces.STYLE_BASE).coerceIn(0, faces.lastIndex)
        faceData = EditorData.build(this)
        color = savedInstanceState?.getString(KEY_COLOR) ?: LockPrefs.string(this, KEY_COLOR)
        size = if (savedInstanceState?.containsKey(KEY_SIZE) == true) savedInstanceState.getInt(KEY_SIZE) else LockPrefs.int(this, KEY_SIZE, 100)
        index = if (savedInstanceState?.containsKey(KEY_INDEX) == true) savedInstanceState.getInt(KEY_INDEX) else index
        wall = savedInstanceState?.getString("wall") ?: LockPrefs.string(this, "editor_wall") ?: ""
        session = EditSession(styled(faces[index], color, size))
        // a screen that was edited before opens with its edits (and can keep adding / removing)
        val custom = savedInstanceState?.getString("custom") ?: LockPrefs.string(this, "editor_custom")
        val savedFace = CustomScreen.face(custom)
        val savedParts = CustomScreen.parts(custom)
        if (savedFace != null && savedParts != null) session.restore(savedFace, savedParts)
        // drawn over the screens page (translucent window), so there is no black frame between them
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, android.R.anim.fade_out)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        // the sheet's tone follows this screen's own picture; until it is measured use the phone's lock wallpaper
        val known = Pics.tone(wall)
        light = if (known != null) known > 0.5f else {
            val wm = WallpaperManager.getInstance(this)
            val wc = wm.getWallpaperColors(WallpaperManager.FLAG_LOCK) ?: wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            ((wc?.colorHints ?: 0) and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        }

        val barRow = FrameLayout(this).apply { setPadding(dp(16), dp(10), dp(16), dp(10)) }
        bar = barRow
        lockBar = barRow
        val cancel = pill("Cancel", 0) { finish() }
        glass += cancel to 20
        texts += cancel
        barRow.addView(cancel, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START))
        // Lock screen | Home screen: what is being looked at; the wallpaper below is shared by both
        val toggle = GlassSegments(this)
        listOf("Lock", "Home").forEachIndexed { i, title ->
            val p = pill(title, 0) { setHome(i == 1) }.apply { setPadding(0, dp(10), 0, dp(10)); gravity = android.view.Gravity.CENTER; minWidth = dp(76) }
            targets += p
            toggle.addView(p)
        }
        glass += toggle to 22
        barRow.addView(toggle, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL))
        barRow.addView(pill("Done", 0xFF4C6FFF.toInt()) { save() }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END))
        barRow.translationZ = dp(8).toFloat()
        root.addView(barRow)

        // ---- edit screen top bar, as in the XMorphClock editor ----
        fun circle(kind: Int, accent: Boolean = false, click: () -> Unit): ImageView {
            val icon = BarIcon(kind, resources.displayMetrics.density)
            if (accent) icon.color(Color.WHITE) else barIcons += icon
            return ImageView(this).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.CENTER
                minimumWidth = dp(48)
                minimumHeight = dp(48)
                if (accent) background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF4C6FFF.toInt()) }
                else glass += this to 24
                setOnClickListener { click() }
                pressScale()
            }
        }
        val closeButton = circle(0) { finish() }
        guidesButton = circle(1) {
            showGuides = !showGuides
            (guidesButton?.drawable as? BarIcon)?.kind = if (showGuides) 1 else 2
            syncOverlay()
        }
        fullscreenButton = circle(5) {
            sheetDown = !sheetDown
            (fullscreenButton?.drawable as? BarIcon)?.kind = if (sheetDown) 6 else 5
            sheetTo(sheetDown)
        }
        val saveButton = circle(7, accent = true) { save() }
        val historyPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), 0, dp(4), 0)
        }
        undoButton = circle(3) { host.undo() }.also { historyPill.addView(it, LinearLayout.LayoutParams(dp(44), dp(48))) }
        redoButton = circle(4) { host.redo() }.also { historyPill.addView(it, LinearLayout.LayoutParams(dp(44), dp(48))) }
        // the two history buttons share one glass pill, so they carry no glass of their own
        glass.removeAll { it.first === undoButton || it.first === redoButton }
        glass += historyPill to 24
        val editRow = FrameLayout(this).apply { setPadding(dp(12), dp(8), dp(12), dp(8)); visibility = View.GONE }
        editRow.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(closeButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(8) })
            addView(guidesButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START or Gravity.CENTER_VERTICAL))
        editRow.addView(historyPill, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        editRow.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(fullscreenButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(8) })
            addView(saveButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.CENTER_VERTICAL))
        editRow.translationZ = dp(8).toFloat()
        editBar = editRow
        root.addView(editRow)

        val stageH = (resources.displayMetrics.heightPixels * 0.72f).toInt()
        val stage = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent) = true
        }
        repeat(3) { i ->
            val page = FrameLayout(this).apply { clipChildren = false }
            val clock = ClockFaceView(this, edited(Math.floorMod(index + i - 1, faces.size))).apply { data = faceData }
            page.addView(LockscreenActivity.FitFace(this, stageH).apply { clipChildren = false; addView(clock) }, FrameLayout.LayoutParams(MATCH, stageH))
            pages += page
            stage.addView(page, FrameLayout.LayoutParams(MATCH, stageH))
        }
        overlay = EditOverlay(this).apply { visibility = View.GONE }
        stage.addView(overlay, FrameLayout.LayoutParams(MATCH, stageH))
        stage.setOnTouchListener(Swipe())
        stageView = stage
        // the clock keeps its lock-screen size; never crop it to the area above the sheet
        stage.clipChildren = false
        root.clipChildren = false
        root.addView(stage, LinearLayout.LayoutParams(MATCH, 0, 1f))

        name = label(15f).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(10))
        }
        texts += name
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        glass += sheet to 30
        dock = sheet
        val handle = View(this).apply {
            background = rounded(0x99808890.toInt(), 3)
        }
        val grip = FrameLayout(this).apply {
            addView(handle, FrameLayout.LayoutParams(dp(44), dp(5), android.view.Gravity.CENTER))
            var from = 0f
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) from = e.rawY
                if (e.actionMasked == MotionEvent.ACTION_MOVE) {
                    val max = (dock.height - dp(110)).coerceAtLeast(0).toFloat()
                    dock.animate().cancel()
                    dock.translationY = ((if (sheetDown) max else 0f) + e.rawY - from).coerceIn(0f, max)
                }
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    val dy = e.rawY - from
                    sheetDown = if (Math.abs(dy) < dp(12)) !sheetDown else dy > 0
                    sheetTo(sheetDown)
                }
                true
            }
        }
        sheet.addView(grip, LinearLayout.LayoutParams(MATCH, dp(28)))
        sheet.addView(name)
        modeRow = segments(listOf("Large", "Small", "AOD"), tabs) { show(it) }
        sheet.addView(modeRow)

        // styles: only the tiles on screen hold a clock, so 86 faces stay smooth
        val cellRow = LinearLayout(this)
        faces.indices.forEach { i ->
            val cell = FrameLayout(this).apply {
                contentDescription = faces[i].name
                setOnClickListener {
                    if (index != i) {
                        guardStyle {
                            index = i
                            apply()
                            pop()
                        }
                    }
                }
            }
            cells += cell
            cellRow.addView(cell, LinearLayout.LayoutParams(dp(70), dp(92)).apply { rightMargin = dp(8) })
        }
        strip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(cellRow)
            setOnScrollChangeListener { _, _, _, _, _ -> fill() }
        }
        val row = LinearLayout(this)
        colors.forEach { c ->
            val dot = View(this).apply {
                contentDescription = c ?: "Original colours"
                setOnClickListener {
                    color = c
                    if (session.dirty) recolorAll(c)
                    apply()
                }
                pressScale()
            }
            dots += dot
            row.addView(dot, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(10) })
        }
        val swatches = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(row)
        }
        seek = GlassSlider(this).apply {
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

                override fun onStartTrackingTouch(s: SeekBar) {
                    from = size
                }

                override fun onStopTrackingTouch(s: SeekBar) {
                    clock(1).scaleX = 1f
                    clock(1).scaleY = 1f
                    if (session.dirty) rescaleAll(size / from.toFloat())
                    apply()
                }
            })
        }
        // one panel at a time: the sheet is only as tall as what it shows
        editPanel = EditPanel(this, host, colors.filterNotNull())
        // the Colour section is the element editor: one place for colour, glass, parts and text
        listOf<View>(strip, editPanel.view, seek, wallStrip()).forEach {
            panels += it
            val height = if (it === editPanel.view) dp(280) else WRAP
            sheet.addView(it, LinearLayout.LayoutParams(MATCH, height).apply { topMargin = dp(12); bottomMargin = dp(10) })
        }
        tabRow = segments(listOf("Style", "Colour", "Size", "Wall"), panelTabs) {
            panel = it
            if (panel != PANEL_EDIT && groupMode) {
                groupMode = false
                groupKeys.clear()
            }
            android.transition.TransitionManager.beginDelayedTransition(dock, soft())
            paintTabs()
            if (panel == PANEL_EDIT) {
                apply()
                if (selectedKey == null) selectedKey = session.face.layers.firstOrNull()?.id
                editPanel.refresh()
                syncOverlay()
            } else syncOverlay()
        }
        panelTabs.forEachIndexed { i, t ->
            t.contentDescription = t.text
            t.text = ""
            t.setCompoundDrawables(null, TabIcon(i, resources.displayMetrics.density), null, null)
            // a top drawable is drawn at the top padding and the (empty) text line still takes room below it, which
            // pushed the icon above the pill's centre: cancel that line and pad evenly so the icon sits dead centre
            t.includeFontPadding = false
            t.compoundDrawablePadding = -t.lineHeight
            t.setPadding(dp(2), dp(12), dp(2), dp(12))
        }
        sheet.addView(tabRow)
        root.addView(sheet, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(12), dp(4), dp(12), dp(10)) })

        scrim = View(this).apply {
            setBackgroundColor(Color.BLACK)
            alpha = 0f
        }
        backdrop = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        fader = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0f
        }
        homeMock = HomeMock(this).apply {
            alpha = 0f
            visibility = View.GONE
        }
        // The stage view ends where the sheet starts (its layout slot), so with the sheet pulled down everything below
        // that edge never reached editTouch. Touches that land outside the stage, the bar and the visible sheet are
        // forwarded to the same editor, so an item can be picked / dragged anywhere on the screen.
        var rootGesture = false
        root.setOnTouchListener { _, e ->
            if (panel != PANEL_EDIT || onHome) { rootGesture = false; return@setOnTouchListener false }
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                val barAt = IntArray(2)
                val dockAt = IntArray(2)
                bar.getLocationOnScreen(barAt)
                dock.getLocationOnScreen(dockAt)
                rootGesture = e.rawY > barAt[1] + bar.height && e.rawY < dockAt[1]
            }
            if (!rootGesture) return@setOnTouchListener false
            val consumed = editTouch(e)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) rootGesture = false
            consumed
        }
        setContentView(FrameLayout(this).apply {
            addView(backdrop, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(fader, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(homeMock, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        })
        // the clock's blur and glass sample the same picture the lock screen shows behind it
        stageView.viewTreeObserver.addOnPreDrawListener { placeLikeLock(); feedBackdrop(); true }
        // ask the engine for a fresh position
        sendBroadcast(android.content.Intent("com.thunder.lock.action.REQUEST_HOOK_REPORT").setPackage("com.android.systemui"))
        // this screen's own picture is in place before the first frame (it is already decoded by the screens page)
        showWall(wall, false)
        apply(false)
        paintTabs()
        window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        enter(root, sheet)
        root.post {
            paintTabs()
            strip.scrollTo((index - 1) * dp(78), 0)
            fill()
        }
        // tell the screens page its card can hand over once this window has drawn
        val top = window.decorView.viewTreeObserver
        top.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                window.decorView.viewTreeObserver.removeOnPreDrawListener(this)
                Handover.shown?.invoke()
                Handover.shown = null
                return true
            }
        })
    }

    /** The clock and wallpaper are already there; only the controls move in. */
    private fun enter(root: View, sheet: View) {
        stageView.alpha = 0f
        stageView.animate().alpha(1f).setStartDelay(30).setDuration(260).setInterpolator(Motion.fluid).start()
        bar.alpha = 0f
        bar.translationY = -dp(18).toFloat()
        bar.animate().alpha(1f).translationY(0f).setStartDelay(60).setDuration(360).setInterpolator(Motion.fluid).start()
        sheet.translationY = dp(360).toFloat()
        sheet.animate().translationY(0f).setStartDelay(40).setDuration(560).setInterpolator(Motion.spring).start()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt(KEY_INDEX, index)
        out.putString("wall", wall)
        out.putString(KEY_COLOR, color)
        out.putInt(KEY_SIZE, size)
        if (::session.isInitialized && session.dirty) out.putString("custom", CustomScreen.encode(session))
    }

    override fun onDestroy() {
        morph?.cancel()
        settleAnim?.cancel()
        if (::stageView.isInitialized) stageView.removeCallbacks(flushRun)
        Handover.shown = null
        io.shutdown()
        super.onDestroy()
    }

    private fun soft() = android.transition.AutoTransition().apply {
        duration = 280
        interpolator = Motion.fluid
    }

    private fun segments(titles: List<String>, into: ArrayList<TextView>, onPick: (Int) -> Unit): View {
        val row = GlassSegments(this)
        titles.forEachIndexed { i, title ->
            val tab = pill(title, 0) { onPick(i) }
            tab.isSingleLine = true
            tab.gravity = android.view.Gravity.CENTER
            tab.setPadding(dp(2), dp(9), dp(2), dp(9))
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
        val edge = GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), 0x59FFFFFF)
        }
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
        if (blur == null || !windowManager.isCrossWindowBlurEnabled) {
            edge.setColor((tint and 0x00FFFFFF) or 0xD0000000.toInt())
            v.background = edge
        } else {
            v.background = LayerDrawable(arrayOf(blur, edge))
        }
    }

    /** "+ Gallery", this screen's current picture, then the ROM designs. One picture, used by the Lock and the Home side. */
    private fun wallStrip(): View {
        wallRow = LinearLayout(this)
        addWallCell("+ Gallery", null, -1) {
            startActivityForResult(Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*"), 2)
        }
        // the ROM folder is read off the UI thread; the cells appear when it is ready
        io.execute {
            val night = isNight(this)
            val designs = WallRepo.load().mapNotNull { d -> d.file(night)?.let { (d.label ?: d.name) to it.path } }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (wall.isNotEmpty() && designs.none { it.second == wall }) addWallCell("Current", wall, 1) { pickWall(wall) }
                designs.forEach { (title, path) -> addWallCell(title, path, -1) { pickWall(path) } }
                markWall()
            }
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(wallRow)
        }
    }

    private fun addWallCell(title: String, path: String?, at: Int, onTap: () -> Unit) {
        if (path != null && wallCells.any { it.first == path }) return
        val box = FrameLayout(this).apply {
            background = rounded(0xCC232844.toInt(), 16)
            clipToOutline = true
            setOnClickListener { onTap() }
            pressScale()
        }
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        box.addView(image, FrameLayout.LayoutParams(MATCH, MATCH))
        box.addView(label(11f).apply {
            text = title
            setShadowLayer(6f, 0f, 1f, Color.BLACK)
        }, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        wallRow.addView(box, if (at < 0) wallRow.childCount else at.coerceAtMost(wallRow.childCount), LinearLayout.LayoutParams(dp(70), dp(92)).apply { rightMargin = dp(8) })
        if (path != null) {
            wallCells += path to box
            Pics.load(path, dp(140)) { image.setImageBitmap(it) }
        }
    }

    private fun markWall() {
        wallCells.forEach { (p, box) ->
            box.foreground = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                if (p == wall) setStroke(dp(3), ACCENT)
            }
        }
    }

    private fun pickWall(path: String) {
        wall = path
        markWall()
        showWall(path, true)
    }

    /** Puts the picture behind the editor: at once when it is in memory, cross-faded otherwise. */
    private val fed = java.util.WeakHashMap<ClockFaceView, android.graphics.Bitmap>()

    /** Same as XMorph's editor canvas: hand each clock the wallpaper and where it sits relative to the clock. */
    private fun placeLikeLock() {
        // the real frame when the lock screen has reported one; otherwise where this ROM's lock puts the clock
        // (left / width as in XMorph's default, top just under the status bar), so the editor never centres it
        val frame = LockFrameReceiver.frame(this, mode != 1)
            ?: com.thunder.lock.domain.model.ClockFrame(left = 0.06f, top = if (mode != 1) 0.045f else 0.04f, width = 0.88f)
        val screen = windowManager.maximumWindowMetrics.bounds
        val stageAt = IntArray(2)
        stageView.getLocationOnScreen(stageAt)
        // the stage's own resting top: the slide-down used in edit mode must not feed back into the clock's place
        stageAt[1] -= stageView.translationY.toInt()
        for (i in 0..2) {
            val clk = clock(i)
            val box = clk.parent as LockscreenActivity.FitFace
            box.lockWidth = (frame.width * screen.width()).toInt()
            box.clipChildren = false
            (box.parent as ViewGroup).clipChildren = false
            clk.translationX = frame.left * screen.width() - clk.left
            clk.translationY = frame.top * screen.height() - stageAt[1] - clk.top
        }
    }

    private fun feedBackdrop() {
        val bitmap = (backdrop.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return
        if (backdrop.width == 0) return
        val screen = IntArray(2)
        backdrop.getLocationOnScreen(screen)
        val fit = maxOf(backdrop.width.toFloat() / bitmap.width, backdrop.height.toFloat() / bitmap.height)
        val w = bitmap.width * fit
        val h = bitmap.height * fit
        val at = IntArray(2)
        val s = stageView.scaleX
        for (i in 0..2) {
            val clk = clock(i)
            if (fed[clk] !== bitmap) {
                fed[clk] = bitmap
                clk.setBackdrop(bitmap)
            }
            clk.getLocationOnScreen(at)
            val left = (screen[0] + (backdrop.width - w) / 2f - at[0]) / s
            val top = (screen[1] + (backdrop.height - h) / 2f - at[1]) / s
            clk.setBackdropFrame(android.graphics.RectF(left, top, left + w / s, top + h / s))
        }
    }

    private fun showWall(path: String, animate: Boolean) {
        if (path.isEmpty()) {
            backdrop.setImageDrawable(null)
            return
        }
        val w = Pics.width(this)
        Pics.load(path, w) { b ->
            if (path != wall || isDestroyed) return@load
            if (!animate || backdrop.drawable == null) {
                backdrop.setImageBitmap(b)
            } else {
                fader.animate().cancel()
                fader.setImageBitmap(b)
                fader.alpha = 0f
                fader.animate().alpha(1f).setDuration(320).setInterpolator(Motion.fluid).withEndAction {
                    backdrop.setImageBitmap(b)
                    fader.alpha = 0f
                }.start()
            }
        }
        // the glass tone follows this picture, not the phone's current one
        Pics.measure(path) { l ->
            if (path == wall && !isDestroyed) {
                val now = l > 0.5f
                if (now != light) {
                    light = now
                    paintTabs()
                }
            }
        }
    }

    @Deprecated("Activity result without AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        if (requestCode == REQ_IMAGE) {
            val app = applicationContext
            io.execute {
                val image = ImageStore(app).import(uri.toString())
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    val (boxes, maxY) = occupied()
                    added(image?.let { session.addImage(it, boxes, maxY) })
                }
            }
            return
        }
        if (requestCode == REQ_FONT) {
            val app = applicationContext
            io.execute {
                val font = FontStore(app).import(uri.toString())
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    if (font == null) {
                        toast("That is not a font file")
                        return@runOnUiThread
                    }
                    editPanel.buildFonts()
                    selectedKey?.let { key ->
                        session.commit(session.withFont(key, font.family))
                        afterEdit()
                    }
                }
            }
            return
        }
        if (requestCode != 2) return
        io.execute {
            val out = java.io.File(filesDir, "screens/${System.currentTimeMillis()}.img")
            out.parentFile?.mkdirs()
            try {
                contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
                Pics.fill(out.path, Pics.width(this))
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    addWallCell("Photo", out.path, 1) { pickWall(out.path) }
                    pickWall(out.path)
                }
            } catch (e: java.io.IOException) {
                out.delete()
            }
        }
    }

    private fun edited(at: Int = index): ClockFace =
        if (session.dirty && at == index) session.face else styled(faces[at], color, size)

    private fun clock(page: Int) = (pages[page].getChildAt(0) as android.view.ViewGroup).getChildAt(0) as ClockFaceView

    private fun load(page: Int) {
        val next = edited(Math.floorMod(index + page - 1, faces.size))
        // while editing, changes land at once (no morph between the old and the new face)
        if (page == 1 && (panel == PANEL_EDIT || session.dirty)) clock(page).editFace(next) else clock(page).face = next
        clock(page).setLargeProgress(large)
        clock(page).setAodProgress(aod)
        pages[page].getChildAt(0).requestLayout()
        pages[page].tag = null
    }

    /** Builds the faces that were left for later (the ones that are off screen). */
    private fun flush() {
        pages.forEachIndexed { i, p -> if (p.tag == true) load(i) }
    }

    /** The visible face is rebuilt now; its neighbours wait until the motion has stopped. */
    private fun apply(rebuild: Boolean = true) {
        // an untouched face follows style / colour / size; its undo history is only dropped when one of those changed
        val base = Triple(index, color, size)
        if (!session.dirty && base != baseOf) {
            session.reset(styled(faces[index], color, size))
            baseOf = base
        }
        if (rebuild) {
            load(1)
            listOf(0, 2).forEach { pages[it].tag = true }
            stageView.removeCallbacks(flushRun)
            stageView.postDelayed(flushRun, 250)
        }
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
        if (::editPanel.isInitialized) {
            editPanel.refresh()
            syncOverlay()
        }
    }

    // ---- editing ---------------------------------------------------------------------------------------------

    private fun toast(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()

    /** Something was committed to the session (or undone): redraw the face and the controls. */
    private fun afterEdit() {
        selectedKey = selectedKey?.takeIf { session.ids(it).isNotEmpty() }
        groupKeys.retainAll { session.ids(it).isNotEmpty() }
        apply()
    }

    /** Changing the style throws the custom edits away, so ask first. */
    private fun guardStyle(go: () -> Unit) {
        if (!session.dirty) {
            go()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Change the style?")
            .setMessage("Your edits to this face are removed.")
            .setPositiveButton("Change") { _, _ ->
                session.reset(styled(faces[index], color, size))
                selectedKey = null
                groupMode = false
                groupKeys.clear()
                go()
            }
            .setNegativeButton("Keep", null)
            .show()
    }

    /** Colour of every element (Colour tab on a face that has custom edits). */
    private fun recolorAll(c: String?) {
        if (c == null) {
            toast("Undo or Reset brings the original colours back")
            return
        }
        val ids = session.face.layers.map { it.id }
        var f = session.face
        EditScope.entries.forEach { sc -> f = com.thunder.lock.domain.editor.FaceEditor.writeColor(f, ids, sc, c) }
        session.commit(f)
    }

    /** Size slider on a face that has custom edits: everything scales together. */
    private fun rescaleAll(factor: Float) {
        if (factor == 1f) return
        val edit = com.thunder.lock.domain.editor.FaceEditor
        var f = edit.scaleGroup(session.face, { true }, true, factor)
        f = edit.scaleGroup(f, { true }, false, factor)
        session.commit(f)
    }

    /** Selection frame, after the clock has laid out. */
    /** Shrinks the stage so the whole clock stays above the sheet while editing. */
    private fun fitStage(sheetY: Float = if (sheetDown) (dock.height - dp(110)).coerceAtLeast(0).toFloat() else 0f) {
        if (dragKey != null) return
        var s = 1f
        var drop = 0f
        if (panel == PANEL_EDIT && !onHome) {
            val a = IntArray(2)
            val b = IntArray(2)
            stageView.getLocationOnScreen(a)
            dock.getLocationOnScreen(b)
            val clk = clock(1)
            val bottom = clk.layerRects().values.maxOfOrNull { it.bottom } ?: return
            val room = b[1] - dock.translationY + sheetY - a[1] - dp(20)
            // the clock sits where the lock screen puts it, which can be above the stage (under the top bar):
            // scale the whole picture and push it down by that much, so it is a smaller copy of the real lock screen
            val above = (clk.top + clk.translationY).coerceAtMost(0f)
            s = (room / (bottom + clk.top + clk.translationY - above)).coerceIn(0.4f, 1f)
            drop = -above * s
        }
        (stageView as ViewGroup).clipChildren = false
        stageView.pivotX = stageView.width / 2f
        stageView.pivotY = 0f
        stageView.animate().scaleX(s).scaleY(s).translationY(drop).setStartDelay(0).setDuration(420).setInterpolator(Motion.spring)
            .withEndAction { overlay.invalidate() }.start()
    }

    private fun syncOverlay() {
        if (!::overlay.isInitialized) return
        val clk = clock(1)
        val showing = panel == PANEL_EDIT && !onHome
        // the edit screen has its own top bar: close, guides, undo / redo, fullscreen, save
        lockBar.visibility = if (showing) View.GONE else View.VISIBLE
        editBar.visibility = if (showing) View.VISIBLE else View.GONE
        bar = if (showing) editBar else lockBar
        undoButton?.alpha = if (session.canUndo) 1f else 0.35f
        redoButton?.alpha = if (session.canRedo) 1f else 0.35f
        overlay.visibility = if (showing) View.VISIBLE else View.GONE
        if (!showing) { fitStage(); return }
        overlay.clock = clk
        clk.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                clk.viewTreeObserver.removeOnPreDrawListener(this)
                val rects = clk.layerRects()
                overlay.selected = listOfNotNull(selectedKey?.let { unionOf(rects, it) })
                overlay.marked = groupKeys.mapNotNull { unionOf(rects, it) }
                overlay.showGuides = showGuides
                overlay.outlines = outlinesOf(clk)
                overlay.align = selectedKey?.takeIf { !groupMode }?.let { session.align(it, mode != 1) }
                overlay.guideX = null
                overlay.guideY = null
                fitStage()
                return true
            }
        })
        clk.invalidate()
    }

    /** Faint outlines of every item but the selected one; dashed when the item is hidden in this state. */
    private fun outlinesOf(clk: ClockFaceView): List<Pair<android.graphics.RectF, Boolean>> {
        val all = clk.layerRects(includeHidden = true) + clk.missingLayerRects()
        val hidden = all.keys - clk.layerRects().keys
        return all.keys.groupBy { ItemGroups.keyOf(it) }.mapNotNull { (key, members) ->
            if (key == selectedKey) null else unionOf(all, key)?.let { it to members.all { m -> m in hidden } }
        }
    }

    private fun pickAlign(a: com.thunder.lock.domain.model.FaceAlign) {
        val key = selectedKey ?: return
        session.commit(session.withAlign(key, mode != 1, a))
        afterEdit()
        editPanel.refresh()
        syncOverlay()
    }

    private fun unionOf(rects: Map<String, android.graphics.RectF>, key: String): android.graphics.RectF? {
        val out = android.graphics.RectF()
        var any = false
        for ((id, r) in rects) {
            if (!ItemGroups.belongs(key, id)) continue
            if (any) out.union(r) else out.set(r)
            any = true
        }
        return if (any) out else null
    }

    /** Finger on the face while the Edit tab is open: select, drag (snaps to the other elements), tap empty space to deselect. */
    private var sheetDown = false
    private var resizing = 0f
    private var anchorX = 0f
    private var anchorY = 0f

    /** Slides the sheet away (handle and mode row stay) so the clock can be edited. */
    private fun sheetTo(down: Boolean) {
        val y = if (down) (dock.height - dp(110)).coerceAtLeast(0).toFloat() else 0f
        fitStage(y)
        dock.animate().translationY(y).setStartDelay(0).setDuration(460).setInterpolator(Motion.spring).start()
    }

    private fun editTouch(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) sheetTo(sheetDown)
        val clk = clock(1)
        val w = clk.width.toFloat()
        if (w <= 0f) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val at = IntArray(2)
                clk.getLocationOnScreen(at)
                val rects = clk.layerRects()
                val s = stageView.scaleX
                resizing = 0f
                overlay.alignAt(e.rawX, e.rawY)?.let { a ->
                    dragKey = null
                    dragMoved = false
                    pickAlign(a)
                    return true
                }
                val handle = overlay.handleAt(e.rawX, e.rawY)
                if (handle == 2 && selectedKey != null) {
                    host.doRemove()
                    return true
                }
                val hit = if (handle == 1) selectedKey else session.keyAt(rects, (e.rawX - at[0]) / s, (e.rawY - at[1]) / s, dp(10).toFloat())
                dragMoved = false
                dragLast = null
                dragKey = null
                if (groupMode) {
                    if (hit != null) {
                        if (!groupKeys.remove(hit)) groupKeys += hit
                        editPanel.refresh()
                        syncOverlay()
                    }
                    return true
                }
                selectedKey = hit
                if (hit != null) {
                    dragKey = hit
                    dragStart = session.snap()
                    dragFace = session.face
                    dragBounds = session.bounds(rects, hit, w)
                    dragOthers = session.otherBounds(rects, hit, w)
                    dragX = e.rawX
                    dragY = e.rawY
                    val box = overlay.box
                    if (handle == 1 && box != null) {
                        val o = IntArray(2)
                        overlay.getLocationOnScreen(o)
                        anchorX = o[0] + box.left * s
                        anchorY = o[1] + box.top * s
                        resizing = Math.hypot((e.rawX - anchorX).toDouble(), (e.rawY - anchorY).toDouble()).toFloat()
                    }
                }
                editPanel.refresh()
                syncOverlay()
            }
            MotionEvent.ACTION_MOVE -> {
                val key = dragKey ?: return true
                val b = dragBounds ?: return true
                val from = dragFace ?: return true
                if (!dragMoved && Math.hypot((e.rawX - dragX).toDouble(), (e.rawY - dragY).toDouble()) < dp(6)) return true
                if (!dragMoved) {
                    dragMoved = true
                    overlay.align = null
                    stageView.parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (resizing > 0f) {
                    val now = Math.hypot((e.rawX - anchorX).toDouble(), (e.rawY - anchorY).toDouble()).toFloat()
                    val sized = session.scaled(from, key, mode != 1, (now / resizing).coerceIn(0.4f, 2.5f))
                    dragLast = sized
                    clk.editFace(sized)
                    syncOverlay()
                    return true
                }
                val dx = (e.rawX - dragX) / (w * stageView.scaleX)
                val dy = (e.rawY - dragY) / (w * stageView.scaleX)
                val snap = session.snapMove(b, dx, dy, dragOthers)
                val fdx = dx + snap.dx
                val fdy = dy + snap.dy
                val next = session.moved(from, key, mode != 1, fdx, fdy)
                dragLast = next
                clk.editFace(next)
                overlay.guideX = snap.guideX
                overlay.guideY = snap.guideY
                overlay.selected = listOf(
                    android.graphics.RectF((b.left + fdx) * w, (b.top + fdy) * w, (b.right + fdx) * w, (b.bottom + fdy) * w)
                )
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val next = dragLast
                val before = dragStart
                if (dragMoved && next != null && before != null && e.actionMasked == MotionEvent.ACTION_UP) {
                    session.commit(before, next)
                } else if (dragMoved) {
                    clk.editFace(session.face)
                }
                dragKey = null
                dragLast = null
                overlay.guideX = null
                overlay.guideY = null
                editPanel.refresh()
                syncOverlay()
            }
        }
        return true
    }

    private fun occupied(): Pair<List<ItemBounds>, Float> {
        val clk = clock(1)
        val w = clk.width.toFloat().coerceAtLeast(1f)
        val rects = clk.layerRects()
        val boxes = session.face.layers.map { session.keyOfLayer(it.id) }.distinct().mapNotNull { session.bounds(rects, it, w) }
        return boxes to (clk.height / w).coerceAtLeast(0.8f)
    }

    private fun showAdd() {
        ElementPicker.show(this) { entry ->
            when (entry.special) {
                ElementCatalog.Special.TEXT -> askText()
                ElementCatalog.Special.IMAGE ->
                    startActivityForResult(Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*"), REQ_IMAGE)
                null -> {
                    val (boxes, maxY) = occupied()
                    val key = entry.kind?.let { session.add(it, "Text", boxes, maxY) }
                    added(key)
                }
            }
        }
    }

    private fun askText() {
        val input = android.widget.EditText(this).apply { hint = "Your text" }
        android.app.AlertDialog.Builder(this)
            .setTitle("Text")
            .setView(android.widget.FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) })
            .setPositiveButton("Add") { _, _ ->
                val (boxes, maxY) = occupied()
                added(session.addText(input.text.toString().ifBlank { "Text" }, boxes, maxY))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun added(key: String?) {
        if (key == null) {
            toast("Not available yet")
            return
        }
        selectedKey = key
        afterEdit()
    }

    /** A small spring when a new face is picked from the strip. */
    private fun pop() {
        val v = pages[1]
        v.animate().cancel()
        v.scaleX = 0.93f
        v.scaleY = 0.93f
        v.animate().scaleX(1f).scaleY(1f).setDuration(480).setInterpolator(Motion.bounce).start()
    }

    private fun place(dx: Float) {
        slide = dx
        val w = resources.displayMetrics.widthPixels.toFloat()
        pages.forEachIndexed { i, p ->
            val x = (i - 1) * w + dx
            val t = (abs(x) / w).coerceAtMost(1f)
            p.translationX = x
            p.alpha = 1f - 0.6f * t
            p.scaleX = 1f - 0.07f * t
            p.scaleY = p.scaleX
        }
    }

    /** Morphs the clock between Large, Small and Always-on, like the lock screen does. */
    private fun show(to: Int) {
        mode = to
        paintTabs()
        if (::editPanel.isInitialized) editPanel.refresh()
        morph?.cancel()
        val l0 = large
        val a0 = aod
        val l1 = if (to == 1) 0f else 1f
        val a1 = if (to == 2) 1f else 0f
        morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520
            interpolator = Motion.fluid
            addUpdateListener {
                val t = it.animatedValue as Float
                large = l0 + (l1 - l0) * t
                aod = a0 + (a1 - a0) * t
                scrim.alpha = if (onHome) 0f else aod
                clock(1).setLargeProgress(large)
                clock(1).setAodProgress(aod)
            }
            start()
        }
        overlay.selected = emptyList()
        stageView.postDelayed({ if (!isDestroyed) syncOverlay() }, 600)
        // the neighbours are off screen: give them the end state directly
        listOf(0, 2).forEach {
            clock(it).setLargeProgress(l1)
            clock(it).setAodProgress(a1)
        }
    }

    /** Lock side shows the clock; Home side shows the wallpaper with the icon grid. Only the wallpaper can be changed there. */
    private fun setHome(on: Boolean) {
        if (on == onHome) return
        onHome = on
        android.transition.TransitionManager.beginDelayedTransition(dock, soft())
        if (on) {
            lastPanel = panel
            panel = 3
        } else {
            panel = lastPanel
        }
        modeRow.visibility = if (on) View.GONE else View.VISIBLE
        tabRow.visibility = if (on) View.GONE else View.VISIBLE
        stageView.animate().alpha(if (on) 0f else 1f).setStartDelay(0).setDuration(300).setInterpolator(Motion.fluid).start()
        homeMock.animate().cancel()
        homeMock.visibility = View.VISIBLE
        homeMock.animate().alpha(if (on) 1f else 0f).setDuration(300).setInterpolator(Motion.fluid).withEndAction {
            if (!onHome) homeMock.visibility = View.GONE
        }.start()
        scrim.animate().alpha(if (on) 0f else aod).setDuration(300).start()
        mark()
        paintTabs()
        syncOverlay()
    }

    private fun paintTabs() {
        val dark = !light || (mode == 2 && !onHome)
        val ink = if (dark) Color.WHITE else 0xFF14161C.toInt()
        glass.forEach { (v, r) -> frost(v, r, dark) }
        texts.forEach { it.setTextColor(ink) }
        barIcons.forEach { it.color(ink) }
        listOf(tabs to mode, panelTabs to panel, targets to if (onHome) 1 else 0).forEach { (list, on) ->
            list.forEachIndexed { i, t ->
                val glide = t.parent as? GlassSegments
                glide?.select(on)
                t.background = rounded(if (i == on && glide == null) ACCENT else 0x00000000, 20)
                t.setTextColor(if (i == on) Color.WHITE else ink)
                (t.compoundDrawables[1] as? TabIcon)?.color(if (i == on) Color.WHITE else ink)
            }
        }
        panels.forEachIndexed { i, v ->
            if (i == panel && v.visibility != View.VISIBLE) {
                v.alpha = 0f
                v.translationY = dp(24).toFloat()
                v.animate().alpha(1f).translationY(0f).setDuration(380).setInterpolator(Motion.spring).start()
            }
            v.visibility = if (i == panel) View.VISIBLE else View.GONE
        }
        seek.isEnabled = mode == 0
        seek.alpha = if (mode == 0) 1f else 0.35f
        barsFor(dark)
        if (::editPanel.isInitialized) editPanel.restyle(ink, dark)
        if (panel == 0) strip.post { fill() }
    }

    private fun mark() {
        name.text = if (onHome) "Home screen" else faces[index].name
        cells.forEachIndexed { i, c ->
            c.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xCC232844.toInt())
                if (i == index) setStroke(dp(3), ACCENT)
            }
        }
    }

    /** The finger drags the faces; on release they spring into place and only the far page is rebuilt (after the motion). */
    private inner class Swipe : View.OnTouchListener {
        private var downX = 0f
        private var ticked = false
        private var tracker: VelocityTracker? = null

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            if (panel == PANEL_EDIT && !onHome) return editTouch(e)
            if (onHome) return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // stop where it is (no jump to the end), and make sure the page about to come in is built
                    settleAnim?.cancel()
                    flush()
                    downX = e.rawX - slide
                    ticked = false
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().apply { addMovement(e) }
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(e)
                    place(e.rawX - downX)
                    if (!ticked && abs(slide) > v.width / 3f) {
                        ticked = true
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.computeCurrentVelocity(1000)
                    val vx = tracker?.xVelocity ?: 0f
                    tracker?.recycle()
                    tracker = null
                    val dx = e.rawX - downX
                    var by = if (abs(dx) > v.width / 3 || abs(vx) > dp(600)) (if (dx < 0) 1 else -1) else 0
                    if (by != 0 && session.dirty) {
                        // the face has custom edits: they stay until Reset or Undo
                        toast("This face has your edits. Reset it first to change the style")
                        by = 0
                    }
                    if (by != 0) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        turn(by, dx)
                    } else if (abs(dx) < dp(8) && e.actionMasked == MotionEvent.ACTION_UP) {
                        hidden = !hidden
                        dock.animate().setStartDelay(0).translationY(if (hidden) dock.height + dp(20).toFloat() else 0f)
                            .setDuration(520).setInterpolator(Motion.spring).start()
                        bar.animate().alpha(if (hidden) 0f else 1f).setDuration(260).start()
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
        // its new face is built once the motion is over, not in the middle of it
        moved.tag = true
        place(dx + by * resources.displayMetrics.widthPixels)
        mark()
    }

    /** Springs back to the middle; a cancelled swipe overshoots a little and returns, like a rubber band. */
    private fun settle() {
        val from = slide
        settleAnim?.cancel()
        settleAnim = ValueAnimator.ofFloat(from, 0f).apply {
            duration = 560
            interpolator = Motion.spring
            addUpdateListener { place(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(a: android.animation.Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(a: android.animation.Animator) {
                    if (!cancelled) flush()
                }
            })
            start()
        }
    }

    private fun save() {
        writeScreen(this, faces[index], index, color, size, if (session.dirty) CustomScreen.encode(session) else null)
        LockPrefs.putString(this, "editor_wall", wall)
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
        const val PANEL_EDIT = 1
        const val REQ_IMAGE = 3
        const val REQ_FONT = 4
        const val MATCH = -1
        const val WRAP = -2
    }
}

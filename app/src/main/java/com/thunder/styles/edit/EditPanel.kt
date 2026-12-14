package com.thunder.styles.edit

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.domain.model.EditScope
import com.thunder.lock.domain.model.FaceAlign
import com.thunder.lock.domain.model.FaceTextEffect
import com.thunder.lock.domain.model.StyleKey
import com.thunder.lock.engine.BundledFonts
import com.thunder.styles.dp
import com.thunder.styles.feed.FontStore
import com.thunder.styles.pressScale
import com.thunder.styles.rounded

/**
 * The "Edit" tab of the editor (Views, no Compose): add / remove / reorder / group, undo and redo, and the settings of the
 * selected element (colour, font, weight, scale, opacity, rotation, effect, align). It only edits the [EditSession];
 * the activity owns the stage and the selection.
 */
internal class EditPanel(private val ctx: Context, private val host: Host, private val colors: List<String>) {

    interface Host {
        val session: EditSession
        val scope: EditScope
        val selected: String?
        val grouping: Boolean
        val groupCount: Int

        /** A change was committed to the session: rebuild the stage and the panel. */
        fun edited()
        fun pick(key: String)

        /** Live preview while a slider moves (not committed yet). */
        fun preview(face: ClockFace)
        fun add()
        fun pickFont()
        fun weatherSettings()
        fun toggleGrouping()
        fun doGroup()
        fun doUngroup()
        fun doRemove()
        fun order(steps: Int)
        fun undo()
        fun redo()
        fun reset()
    }

    private val large get() = host.scope != EditScope.SMALL
    private val chips = ArrayList<TextView>()
    private val labels = ArrayList<TextView>()
    private val seeks = ArrayList<SeekBar>()
    private var ink = Color.WHITE
    private var dark = true

    private val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val top = row()
    private val selectionBlock = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val textBlock = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    // the settings of the selected item, one category at a time
    private fun page() = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val partsBlock = page()
    private val colourBlock = page()
    private val styleBlock = page()
    private val sizeBlock = page()
    private val textPage = page()
    private val blocks = listOf(partsBlock, colourBlock, styleBlock, sizeBlock, textPage)
    private val categoryRow = com.thunder.styles.GlassSegments(ctx)
    // "ITEM" + the name of what is selected, like the XMorphClock panel title
    private val panelKind = TextView(ctx).apply {
        text = "ITEM"
        textSize = 11f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        letterSpacing = 0.12f
        setTextColor(0xFF4C6FFF.toInt())
    }
    private val panelName = label("", 20f).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD }
    private val categoryTabs = ArrayList<TextView>()
    private var category = 0
    private val noText = label("This item has no text settings.", 14f).apply { setPadding(ctx.dp(2), ctx.dp(16), 0, 0) }
    private val actions = row()
    private val dots = row()
    private val looks = row()
    private val fonts = row()
    private val hint = label("Tap the clock to change it. Drag to move; resize with the corner knob or the Size slider.", 14f)

    private lateinit var undoChip: TextView
    private lateinit var redoChip: TextView
    private lateinit var groupChip: TextView
    private lateinit var ungroupChip: TextView
    private lateinit var textChip: TextView
    private val effectChips = ArrayList<Pair<FaceTextEffect, TextView>>()
    private val dotViews = ArrayList<Pair<String, View>>()
    private val fontChips = ArrayList<Pair<String, TextView>>()
    private lateinit var scale: SeekBar
    private lateinit var weight: SeekBar
    private lateinit var opacity: SeekBar
    private lateinit var rotation: SeekBar
    private val geometry = ArrayList<Triple<SeekBar, TextView, StyleKey>>()
    private val parts = row()
    private val hsv = FloatArray(3)
    private lateinit var pickers: List<com.thunder.styles.GlassSlider>
    private lateinit var glassRow: View
    private lateinit var glassBar: SeekBar
    private lateinit var glassText: TextView
    private var lastKey: String? = null
    private val scaleText = label("", 12f)
    private val weightText = label("", 12f)
    private val opacityText = label("", 12f)
    private val rotationText = label("", 12f)

    /** What the slider moves, with the face it started from. */
    private class Drag(val before: EditSession.Snap, val base: ClockFace)

    val view: View

    init {
        val s = host
        top.first.apply {
            addView(chip("+ Add") { s.add() })
            undoChip = chip("Undo") { s.undo() }.also { addView(it) }
            redoChip = chip("Redo") { s.redo() }.also { addView(it) }
            groupChip = chip("Group") { if (s.grouping && s.groupCount >= 2) s.doGroup() else s.toggleGrouping() }.also { addView(it) }
            addView(chip("Reset") { s.reset() })
            addView(chip("Weather") { s.weatherSettings() })
        }
        column.addView(top.second)
        column.addView(hint, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(8) })

        // ---- Parts: pick a part, stack order, ungroup, delete, nudge ----
        partsBlock.addView(section("Parts"))
        partsBlock.addView(parts.second)
        actions.first.apply {
            addView(chip("Bring forward") { s.order(1) })
            addView(chip("Send back") { s.order(-1) })
            ungroupChip = chip("Ungroup") { s.doUngroup() }.also { addView(it) }
            addView(chip("Delete") { s.doRemove() })
        }
        partsBlock.addView(section("Order"))
        partsBlock.addView(actions.second)
        val nudge = row()
        listOf(Triple("←", -1, 0), Triple("→", 1, 0), Triple("↑", 0, -1), Triple("↓", 0, 1)).forEach { (t, x, y) ->
            nudge.first.addView(chip(t) {
                host.session.commit(host.session.moved(host.session.face, key(), large, x * 0.005f, y * 0.005f))
                host.edited()
            })
        }
        partsBlock.addView(section("Position"))
        partsBlock.addView(nudge.second)

        // ---- Colour ----
        colors.forEach { c ->
            val dot = View(ctx).apply {
                setOnClickListener { recolor(c) }
                pressScale()
            }
            dotViews += c to dot
            dots.first.addView(dot, LinearLayout.LayoutParams(ctx.dp(34), ctx.dp(34)).apply { rightMargin = ctx.dp(8) })
        }
        colourBlock.addView(section("Colour"))
        colourBlock.addView(dots.second)

        // custom colour: hue, saturation, brightness, each track showing what it will give
        fun picker(title: String, max: Int, index: Int): com.thunder.styles.GlassSlider {
            val text = label("", 12f)
            val made = slider(title, text, 0, max, 0) { base, v ->
                hsv[index] = if (index == 0) v.toFloat() else v / 100f
                spectra()
                text.text = v.toString()
                host.session.withColor(base, key(), host.scope, String.format("#%06X", Color.HSVToColor(hsv) and 0xFFFFFF))
            }
            colourBlock.addView(made.first)
            return made.second as com.thunder.styles.GlassSlider
        }
        pickers = listOf(picker("Tint", 360, 0), picker("Strength of colour", 100, 1), picker("Brightness", 100, 2))

        // ---- Style: effect, glass, opacity (alignment is on the stage, under the selected item) ----
        FaceTextEffect.entries.forEach { e ->
            val c = chip(e.name.lowercase().replaceFirstChar { it.uppercase() }) { effect(e) }
            effectChips += e to c
            looks.first.addView(c)
        }
        styleBlock.addView(section("Effect"))
        styleBlock.addView(looks.second)

        val glassText = label("", 12f)
        val glassMade = slider("Glass amount", glassText, 0, 100, 50) { base, v -> host.session.write(base, key(), host.scope, StyleKey.EFFECT_TINT, v / 100f) }
        glassRow = glassMade.first
        glassBar = glassMade.second
        this.glassText = glassText
        styleBlock.addView(glassRow)
        opacity = slider("Opacity", opacityText, 0, 100, 100) { base, v -> host.session.write(base, key(), host.scope, StyleKey.OPACITY, v / 100f) }.also { styleBlock.addView(it.first) }.second

        // geometry sliders (title, style key) land in the block they belong to
        fun geo(into: LinearLayout, title: String, style: StyleKey, min: Int, max: Int, start: Int, value: (Int) -> Float) {
            val text = label("", 12f)
            val made = slider(title, text, min, max, start) { base, v -> host.session.write(base, key(), host.scope, style, value(v)) }
            into.addView(made.first)
            geometry += Triple(made.second, text, style)
        }

        // ---- Size: scale, rotation, stretch, tilt ----
        scale = slider("Size", scaleText, 40, 250, 100) { base, v -> host.session.scaled(base, key(), large, v / 100f) }.also { sizeBlock.addView(it.first) }.second
        rotation = slider("Rotation", rotationText, -180, 180, 0) { base, v -> host.session.write(base, key(), host.scope, StyleKey.ROTATION, v.toFloat()) }.also { sizeBlock.addView(it.first) }.second
        geo(sizeBlock, "Stretch width %", StyleKey.STRETCH_X, 50, 200, 100) { it / 100f }
        geo(sizeBlock, "Stretch height %", StyleKey.STRETCH, 50, 200, 100) { it / 100f }
        geo(sizeBlock, "Tilt X", StyleKey.TILT_X, -45, 45, 0) { it.toFloat() }
        geo(sizeBlock, "Tilt Y", StyleKey.TILT_Y, -45, 45, 0) { it.toFloat() }

        // ---- Text: only for items that have text ----
        textChip = chip("Edit text") { editText() }
        textBlock.addView(textChip.let { row().also { r -> r.first.addView(textChip) }.second })
        textBlock.addView(section("Font"))
        textBlock.addView(fonts.second)
        weight = slider("Weight", weightText, 100, 900, 500) { base, v -> host.session.write(base, key(), host.scope, StyleKey.WEIGHT, v.toFloat()) }.also { textBlock.addView(it.first) }.second
        geo(textBlock, "Letter spacing", StyleKey.TRACKING, -20, 50, 0) { it / 100f }
        geo(textBlock, "Line height %", StyleKey.LINE_HEIGHT, 60, 160, 100) { it / 100f }
        geo(textBlock, "Font width %", StyleKey.WIDTH, 50, 200, 100) { host.session.read(key(), host.scope, StyleKey.WIDTH) * it / 100f }
        geo(textBlock, "Font height %", StyleKey.HEIGHT, 50, 200, 100) { host.session.read(key(), host.scope, StyleKey.HEIGHT) * it / 100f }
        textPage.addView(textBlock)
        textPage.addView(noText)

        // ---- category switcher (the same gliding glass as the rest of the editor) ----
        listOf("Parts", "Colour", "Style", "Size", "Text").forEachIndexed { i, title ->
            val tab = TextView(ctx).apply {
                text = title
                textSize = 13f
                isSingleLine = true
                gravity = Gravity.CENTER
                setPadding(ctx.dp(2), ctx.dp(9), ctx.dp(2), ctx.dp(9))
                setOnClickListener { show(i) }
                pressScale()
            }
            categoryTabs += tab
            categoryRow.addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
        }
        selectionBlock.addView(panelKind, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ctx.dp(6) })
        selectionBlock.addView(panelName)
        selectionBlock.addView(categoryRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(10) })
        blocks.forEach { selectionBlock.addView(it) }
        column.addView(selectionBlock)

        view = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            addView(column, ViewGroup.LayoutParams(-1, -2))
        }
        buildFonts()
        show(0)
        refresh()
    }

    /** Opens one category of the selected item's settings. */
    private fun show(i: Int) {
        if (i != category) android.transition.TransitionManager.beginDelayedTransition(column)
        category = i
        blocks.forEachIndexed { k, b -> b.visibility = if (k == i) View.VISIBLE else View.GONE }
        categoryRow.select(i)
        paint()
    }

    private fun spectra() {
        pickers[0].spectrum = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) }
        pickers[1].spectrum = intArrayOf(Color.HSVToColor(floatArrayOf(hsv[0], 0f, hsv[2])), Color.HSVToColor(floatArrayOf(hsv[0], 1f, hsv[2])))
        pickers[2].spectrum = intArrayOf(Color.BLACK, Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], 1f)))
    }

    private fun key(): String = host.selected.orEmpty()

    // ---- state --------------------------------------------------------------------------------------------------

    /** Reads the session and the selection into the controls. */
    fun refresh() {
        val s = host.session
        val key = host.selected
        undoChip.alpha = if (s.canUndo) 1f else 0.35f
        redoChip.alpha = if (s.canRedo) 1f else 0.35f
        groupChip.text = when {
            host.grouping && host.groupCount >= 2 -> "Group ${host.groupCount}"
            host.grouping -> "Pick items"
            else -> "Group"
        }
        hint.text = if (host.grouping) "Tap the items to group, then tap Group." else "Tap the clock to change it. Drag to move; resize with the corner knob or the Size slider."
        hint.visibility = if (key == null || host.grouping) View.VISIBLE else View.GONE
        selectionBlock.visibility = if (key == null || host.grouping) View.GONE else View.VISIBLE
        if (key != null) {
            ungroupChip.visibility = if (s.isGroup(key)) View.VISIBLE else View.GONE
            panelKind.text = if (s.isGroup(key)) "GROUP" else "ITEM"
            panelName.text = (s.textOf(key)?.takeIf { it.isNotBlank() } ?: key.substringAfterLast(':').replace('_', ' ')).replaceFirstChar { it.uppercase() }
            val text = s.fontOf(key) != null
            textBlock.visibility = if (text) View.VISIBLE else View.GONE
            noText.visibility = if (text) View.GONE else View.VISIBLE
            textChip.visibility = if (s.textOf(key) != null) View.VISIBLE else View.GONE
            Color.colorToHSV(runCatching { Color.parseColor(s.color(key, host.scope)) }.getOrDefault(Color.WHITE), hsv)
            pickers.forEachIndexed { i, bar -> bar.progress = (if (i == 0) hsv[0] else hsv[i] * 100).toInt(); bar.invalidate() }
            spectra()
            glassRow.visibility = if (s.effect(key, host.scope)?.name == "GLASS") View.VISIBLE else View.GONE
            set(glassBar, glassText, (s.read(key, host.scope, StyleKey.EFFECT_TINT) * 100).toInt(), "%")
            parts.first.removeAllViews()
            s.face.layers.forEach { layer ->
                val name = s.textOf(layer.id)?.takeIf { it.isNotBlank() } ?: layer.id.replace('_', ' ')
                val c = chip(name) { host.pick(layer.id) }
                chips.remove(c)
                c.setTextColor(if (layer.id == key) Color.WHITE else ink)
                c.background = if (layer.id == key) ctx.rounded(0xFF30D158.toInt(), 18) else com.thunder.styles.glassButton(0x26808890, ctx.resources.displayMetrics.density)
                parts.first.addView(c)
            }
            set(scale, scaleText, 100, "%")
            geometry.forEach { (bar, text, style) ->
                val v = s.read(key, host.scope, style)
                when (style) {
                    StyleKey.WIDTH, StyleKey.HEIGHT -> set(bar, text, 100, "%")
                    StyleKey.TILT_X, StyleKey.TILT_Y -> set(bar, text, v.toInt(), "°")
                    else -> set(bar, text, Math.round(v * 100), "")
                }
            }
            if (key != lastKey) {
                selectionBlock.alpha = 0f
                selectionBlock.translationY = ctx.dp(28).toFloat()
                selectionBlock.animate().alpha(1f).translationY(0f).setDuration(420).setInterpolator(com.thunder.styles.Motion.spring).start()
            }
            set(rotation, rotationText, s.read(key, host.scope, StyleKey.ROTATION).toInt(), "°")
            set(opacity, opacityText, (s.read(key, host.scope, StyleKey.OPACITY) * 100f).toInt(), "%")
            set(weight, weightText, s.read(key, host.scope, StyleKey.WEIGHT).toInt(), "")
        }
        lastKey = key
        paint()
    }

    /** Light or dark glass behind the panel. */
    fun restyle(ink: Int, dark: Boolean) {
        this.ink = ink
        this.dark = dark
        paint()
    }

    private fun paint() {
        val s = host.session
        val key = host.selected
        val chipFill = if (dark) 0x26FFFFFF else 0x1A000000
        categoryTabs.forEachIndexed { i, t -> t.setTextColor(if (i == category) Color.WHITE else ink) }
        chips.forEach { it.setTextColor(ink); it.background = com.thunder.styles.glassButton(chipFill, ctx.resources.displayMetrics.density) }
        labels.forEach { it.setTextColor(ink and 0x00FFFFFF or 0xB3000000.toInt()) }
        val tint = ColorStateList.valueOf(ACCENT)
        seeks.forEach { it.progressTintList = tint; it.thumbTintList = tint }
        if (host.grouping) groupChip.background = ctx.rounded(0xFFFFB020.toInt(), 18)
        if (key == null) return
        val color = s.color(key, host.scope).uppercase()
        dotViews.forEach { (c, v) ->
            val on = c.equals(color, true)
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(c))
                setStroke(ctx.dp(if (on) 3 else 1), if (on) ACCENT else 0x55808080)
            }
        }
        val effect = s.effect(key, host.scope)
        effectChips.forEach { (e, c) -> mark(c, e == effect) }
        val font = s.fontOf(key).orEmpty()
        fontChips.forEach { (f, c) -> mark(c, font.substringBefore('?') == f) }
    }

    private fun mark(chip: TextView, on: Boolean) {
        if (on) {
            chip.background = ctx.rounded(0xFF30D158.toInt(), 18)
            chip.setTextColor(Color.WHITE)
        }
    }

    // ---- edits ----------------------------------------------------------------------------------------------------

    private fun recolor(c: String) {
        val key = host.selected ?: return
        val s = host.session
        val next = listOf(EditScope.LARGE, EditScope.SMALL).fold(s.face) { f, scope -> s.withColor(f, key, scope, c) }
        s.commit(if (host.scope == EditScope.AOD) s.withColor(next, key, EditScope.AOD, c) else next)
        host.edited()
    }

    private fun effect(e: FaceTextEffect) {
        val key = host.selected ?: return
        host.session.commit(host.session.withEffect(key, host.scope, e))
        host.edited()
    }

    private fun align(a: FaceAlign) {
        val key = host.selected ?: return
        host.session.commit(host.session.withAlign(key, large, a))
        host.edited()
    }

    private fun font(id: String) {
        val key = host.selected ?: return
        host.session.commit(host.session.withFont(key, id))
        host.edited()
    }

    private fun editText() {
        val key = host.selected ?: return
        val current = host.session.textOf(key) ?: return
        val input = EditText(ctx).apply {
            setText(current)
            inputType = InputType.TYPE_CLASS_TEXT
            setSelection(current.length)
        }
        AlertDialog.Builder(ctx)
            .setTitle("Text")
            .setView(android.widget.FrameLayout(ctx).apply { setPadding(ctx.dp(20), ctx.dp(8), ctx.dp(20), 0); addView(input) })
            .setPositiveButton("OK") { _, _ ->
                host.session.commit(host.session.withText(key, input.text.toString()))
                host.edited()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---- font chips -----------------------------------------------------------------------------------------------------

    /** Bundled fonts and the ones the user imported; the import chip hands over to the activity's picker. */
    fun buildFonts() {
        fonts.first.removeAllViews()
        fontChips.clear()
        fonts.first.addView(chip("+ Import") { host.pickFont() })
        val imported = try { FontStore(ctx).list() } catch (_: Exception) { emptyList() }
        imported.forEach { u ->
            val c = chip(u.name) { font(u.family) }
            fontChips += u.family to c
            fonts.first.addView(c)
        }
        BundledFonts.ids.keys.filter { it != "symbols" }.forEach { name ->
            val id = BundledFonts.SCHEME + name
            val c = chip(name.replace('_', ' ').replaceFirstChar { it.uppercase() }) { font(id) }
            fontChips += id to c
            fonts.first.addView(c)
        }
        paint()
    }

    // ---- building blocks ----------------------------------------------------------------------------------------------

    private fun row(): Pair<LinearLayout, HorizontalScrollView> {
        val inner = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        val scroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(ctx.dp(24))
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(inner)
        }
        return inner to scroll
    }

    private fun label(text: String, sp: Float) = TextView(ctx).apply {
        this.text = text
        textSize = sp
        labels += this
    }

    private fun section(title: String) = label(title, 12f).apply { setPadding(ctx.dp(2), ctx.dp(12), 0, ctx.dp(6)) }

    private fun chip(title: String, onTap: () -> Unit): TextView = TextView(ctx).apply {
        text = title
        textSize = 13f
        gravity = Gravity.CENTER
        setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(14), ctx.dp(8))
        setOnClickListener { onTap() }
        pressScale()
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { rightMargin = ctx.dp(8) }
        chips += this
    }

    private var drag: Drag? = null

    /**
     * Title + value on one line, slider below. [apply] turns (face the drag started from, slider value) into the previewed
     * face; the change is committed to the session once, when the finger lifts.
     */
    private fun slider(title: String, value: TextView, min: Int, max: Int, start: Int, apply: (ClockFace, Int) -> ClockFace): Pair<View, SeekBar> {
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(ctx)
        head.addView(label(title, 12f), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(value)
        box.addView(head, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(10) })
        val bar = com.thunder.styles.GlassSlider(ctx).apply {
            this.min = min
            this.max = max
            progress = start
            seeks += this
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                private var last: ClockFace? = null

                override fun onStartTrackingTouch(s: SeekBar) {
                    drag = Drag(host.session.snap(), host.session.face)
                    last = null
                }

                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    if (!user) return
                    val d = drag ?: return
                    value.text = p.toString()
                    val f = apply(d.base, p)
                    last = f
                    host.preview(f)
                }

                override fun onStopTrackingTouch(s: SeekBar) {
                    val d = drag ?: return
                    drag = null
                    last?.let { host.session.commit(d.before, it) }
                    host.edited()
                }
            })
        }
        box.addView(bar, LinearLayout.LayoutParams(-1, -2))
        return box to bar
    }

    private fun set(bar: SeekBar, text: TextView, v: Int, unit: String) {
        bar.progress = v.coerceIn(bar.min, bar.max)
        bar.invalidate()
        text.text = "$v$unit"
    }

    private companion object {
        const val ACCENT = 0xFF4C6FFF.toInt()
    }
}

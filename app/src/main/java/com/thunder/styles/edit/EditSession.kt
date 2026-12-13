package com.thunder.styles.edit

import android.graphics.RectF
import com.thunder.lock.domain.editor.CustomFaces
import com.thunder.lock.domain.editor.ElementFactory
import com.thunder.lock.domain.editor.FaceComposer
import com.thunder.lock.domain.editor.FaceEditor
import com.thunder.lock.domain.editor.ItemGrouping
import com.thunder.lock.domain.editor.ItemGroups
import com.thunder.lock.domain.editor.ItemPlacer
import com.thunder.lock.domain.editor.ItemSnapper
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.domain.model.ComposedFaces
import com.thunder.lock.domain.model.Composition
import com.thunder.lock.domain.model.EditScope
import com.thunder.lock.domain.model.ElementKind
import com.thunder.lock.domain.model.FaceAlign
import com.thunder.lock.domain.model.FaceImage
import com.thunder.lock.domain.model.FaceTextEffect
import com.thunder.lock.domain.model.ItemBounds
import com.thunder.lock.domain.model.SnapResult
import com.thunder.lock.domain.model.StyleKey
import com.thunder.lock.domain.model.UngroupedItem
import com.thunder.lock.domain.model.FaceLayerType

/**
 * The state of one face while it is being edited: the composed face the engine draws, the parts it was composed from
 * (clock + element faces + [Composition]) and an undo / redo history.
 *
 * Add / remove / reorder / group go through [Composition] (the same system as XMorphClock); property edits (colour,
 * weight, size, effect, align, move) are written straight into the composed face and folded back into the parts
 * ([FaceComposer.decompose]) before the next structural change.
 */
internal class EditSession(base: ClockFace) {

    class Snap(val face: ClockFace, val parts: ComposedFaces)

    var face: ClockFace = base
        private set
    var parts: ComposedFaces = ComposedFaces(base, emptyMap(), Composition())
        private set

    private val undo = ArrayList<Snap>()
    private val redo = ArrayList<Snap>()

    private var restored = false

    /** True once the face differs from its preset: edited here, or opened from a saved custom screen. */
    val dirty: Boolean get() = restored || undo.isNotEmpty()
    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun reset(base: ClockFace) {
        face = base
        parts = ComposedFaces(base, emptyMap(), Composition())
        restored = false
        undo.clear()
        redo.clear()
    }

    /** Re-opens a saved custom screen. */
    fun restore(face: ClockFace, parts: ComposedFaces) {
        this.face = face
        this.parts = parts
        restored = true
        undo.clear()
        redo.clear()
    }

    fun snap() = Snap(face, parts)

    /** [before] is the state the edit started from (taken with [snap]); [next] is the result. */
    fun commit(before: Snap, next: ClockFace, nextParts: ComposedFaces = parts) {
        if (next == before.face && nextParts == before.parts) return
        undo += before
        if (undo.size > MAX_HISTORY) undo.removeAt(0)
        redo.clear()
        face = next
        parts = nextParts
    }

    fun commit(next: ClockFace, nextParts: ComposedFaces = parts) = commit(snap(), next, nextParts)

    fun undo(): Boolean {
        val s = undo.removeLastOrNull() ?: return false
        redo += snap()
        face = s.face
        parts = s.parts
        return true
    }

    fun redo(): Boolean {
        val s = redo.removeLastOrNull() ?: return false
        undo += snap()
        face = s.face
        parts = s.parts
        return true
    }

    // ---- items -----------------------------------------------------------------------------------------------

    fun belongs(key: String): (String) -> Boolean = { id -> ItemGroups.belongs(key, id) }

    fun ids(key: String): List<String> = face.layers.filter { ItemGroups.belongs(key, it.id) }.map { it.id }

    fun keyOfLayer(id: String): String = ItemGroups.keyOf(id)

    /** The item (clock, element, group) under a point, in the clock view's own pixels. Front-most wins. */
    fun keyAt(rects: Map<String, RectF>, x: Float, y: Float, pad: Float): String? {
        for (layer in face.layers.asReversed()) {
            val r = rects[layer.id] ?: continue
            if (x >= r.left - pad && x <= r.right + pad && y >= r.top - pad && y <= r.bottom + pad) return keyOfLayer(layer.id)
        }
        return null
    }

    /** Bounds of one item in fractions of the face width. */
    fun bounds(rects: Map<String, RectF>, key: String, width: Float): ItemBounds? {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        var any = false
        for ((id, rect) in rects) {
            if (!ItemGroups.belongs(key, id)) continue
            any = true
            l = minOf(l, rect.left); t = minOf(t, rect.top); r = maxOf(r, rect.right); b = maxOf(b, rect.bottom)
        }
        return if (any && width > 0f) ItemBounds(l / width, t / width, r / width, b / width) else null
    }

    fun otherBounds(rects: Map<String, RectF>, key: String, width: Float): List<ItemBounds> =
        face.layers.map { keyOfLayer(it.id) }.distinct().filter { it != key }.mapNotNull { bounds(rects, it, width) }

    fun snapMove(moving: ItemBounds, dx: Float, dy: Float, others: List<ItemBounds>): SnapResult {
        val shifted = ItemBounds(moving.left + dx, moving.top + dy, moving.right + dx, moving.bottom + dy)
        return ItemSnapper.snap(shifted, others)
    }

    fun moved(from: ClockFace, key: String, large: Boolean, dx: Float, dy: Float): ClockFace =
        FaceEditor.moveGroup(from, belongs(key), large, dx, dy)

    // ---- properties (always on the selected item) --------------------------------------------------------------

    fun read(key: String, scope: EditScope, style: StyleKey): Float {
        val id = ids(key).firstOrNull() ?: return 0f
        return FaceEditor.read(face, id, scope, style)
    }

    fun write(base: ClockFace, key: String, scope: EditScope, style: StyleKey, value: Float): ClockFace =
        FaceEditor.write(base, ids(key), scope, style, value)

    fun color(key: String, scope: EditScope): String = ids(key).firstOrNull()?.let { FaceEditor.readColor(face, it, scope) }.orEmpty()

    fun withColor(base: ClockFace, key: String, scope: EditScope, color: String): ClockFace =
        FaceEditor.writeColor(base, ids(key), scope, color)

    fun effect(key: String, scope: EditScope): FaceTextEffect? = ids(key).firstOrNull()?.let { FaceEditor.readEffect(face, it, scope) }

    fun withEffect(key: String, scope: EditScope, effect: FaceTextEffect): ClockFace =
        FaceEditor.writeEffect(face, ids(key), scope, effect)

    fun align(key: String, large: Boolean): FaceAlign? = FaceEditor.groupAlign(face, belongs(key), large)

    fun withAlign(key: String, large: Boolean, align: FaceAlign): ClockFace =
        FaceEditor.alignGroup(face, belongs(key), large, align)

    fun scaled(base: ClockFace, key: String, large: Boolean, factor: Float): ClockFace =
        FaceEditor.scaleGroup(base, belongs(key), large, factor)

    fun withFont(key: String, font: String): ClockFace =
        FaceEditor.updateLayers(face, ids(key)) { if (hasFont(it)) it.copy(font = font) else it }

    private fun hasFont(l: com.thunder.lock.domain.model.FaceLayer): Boolean =
        !(l.isImage || l.isIcon || l.isHand || l.isHosted || l.type == FaceLayerType.CARD || l.type == FaceLayerType.GAUGE || l.type == FaceLayerType.SPACER)

    fun fontOf(key: String): String? =
        face.layers.firstOrNull { ItemGroups.belongs(key, it.id) && hasFont(it) }?.font

    fun textOf(key: String): String? =
        face.layers.firstOrNull { ItemGroups.belongs(key, it.id) && it.type == FaceLayerType.TEXT }?.format

    fun withText(key: String, text: String): ClockFace =
        FaceEditor.updateLayers(face, ids(key)) { if (it.type == FaceLayerType.TEXT) it.copy(format = text) else it }

    // ---- structure (composition) ------------------------------------------------------------------------------------

    val items get() = parts.composition.items

    fun itemIdOf(key: String): Int? = ItemGroups.itemId(key) ?: synced().composition.clockItem?.id

    fun keyOfItemId(id: Int): String {
        val item = parts.composition.item(id)
        return ItemGroups.keyOfItem(id, item?.clock == true)
    }

    private fun synced(): ComposedFaces = FaceComposer.decompose(face, parts)

    private fun nextStyle(p: ComposedFaces): Int = (p.widgets.keys.maxOrNull() ?: (FIRST_STYLE - 1)) + 1

    /** Adds an element (or a ready made element face). Returns the key of the new item, or null if nothing was made. */
    fun add(kind: ElementKind, text: String, occupied: List<ItemBounds>, maxY: Float): String? {
        if (kind == ElementKind.TIME && synced().composition.clockItem == null) return addClock()
        val specs = ElementFactory.create(kind, text)
        val element = CustomFaces.element(kind.name, specs) ?: return null
        return addFace(element, occupied, maxY, specs.maxOfOrNull { it.size } ?: DEFAULT_H)
    }

    fun addText(text: String, occupied: List<ItemBounds>, maxY: Float): String? =
        addFace(CustomFaces.text("Text", text), occupied, maxY, 0.06f)

    fun addImage(image: FaceImage, occupied: List<ItemBounds>, maxY: Float): String? {
        val element = CustomFaces.image("Image", image)
        return addFace(element, occupied, maxY, if (image.aspect > 1.6f) 0.2f else 0.34f)
    }

    private fun addFace(widget: ClockFace, occupied: List<ItemBounds>, maxY: Float, size: Float): String? {
        val p = synced()
        val style = nextStyle(p)
        val w = (widget.span * 0.2f).coerceIn(0.2f, 0.8f)
        val h = (size * 1.3f).coerceIn(0.05f, 0.5f)
        val spot = ItemPlacer.place(occupied, w, h, 0.08f, maxY)
        val id = p.composition.nextId
        val next = p.copy(widgets = p.widgets + (style to widget), composition = p.composition.add(style, spot, null))
        commit(FaceComposer.compose(next), next)
        return ItemGroups.keyOfItem(id, false)
    }

    /** Brings the clock back after it was removed. */
    fun addClock(): String? {
        val p = synced()
        if (p.composition.clockItem != null) return null
        val next = p.copy(composition = p.composition.withClock())
        commit(FaceComposer.compose(next), next)
        return ItemGroups.keyOfItem(next.composition.clockItem?.id ?: return null, true)
    }

    fun canRemove(): Boolean = parts.composition.items.size > 1

    fun remove(key: String): Boolean {
        val p = synced()
        if (p.composition.items.size <= 1) return false
        val id = ItemGroups.itemId(key) ?: p.composition.clockItem?.id ?: return false
        val next = p.copy(composition = p.composition.remove(id))
        commit(FaceComposer.compose(next), next)
        return true
    }

    fun order(key: String, steps: Int): Boolean {
        val p = synced()
        val id = ItemGroups.itemId(key) ?: p.composition.clockItem?.id ?: return false
        val moved = p.composition.moveAroundDepth(id, steps)
        if (moved == p.composition) return false
        val next = p.copy(composition = moved)
        commit(FaceComposer.compose(next), next)
        return true
    }

    fun isGroup(key: String): Boolean {
        val id = ItemGroups.itemId(key) ?: return false
        val item = parts.composition.item(id) ?: return false
        return !item.clock && parts.widgets[item.style]?.category == CustomFaces.GROUP_CATEGORY
    }

    /** Several items become one: moved, scaled and removed together. Returns the new item's key. */
    fun group(keys: List<String>): String? {
        val p = synced()
        val ids = keys.mapNotNull { ItemGroups.itemId(it) ?: p.composition.clockItem?.id }.distinct()
        if (ids.size < 2) return null
        val nested = ids.filter { id -> p.composition.item(id)?.let { !it.clock && p.widgets[it.style]?.category == CustomFaces.GROUP_CATEGORY } == true }.toSet()
        val composed = FaceComposer.compose(p)
        val groupFace = ItemGrouping.group(composed, ids, nested, "Group") ?: return null
        val style = nextStyle(p)
        val id = p.composition.nextId
        val next = p.copy(widgets = p.widgets + (style to groupFace), composition = p.composition.group(ids, style))
        commit(FaceComposer.compose(next), next)
        return ItemGroups.keyOfItem(id, false)
    }

    fun ungroup(key: String): Boolean {
        val p = synced()
        val id = ItemGroups.itemId(key) ?: return false
        val item = p.composition.item(id) ?: return false
        val widget = p.widgets[item.style] ?: return false
        if (widget.category != CustomFaces.GROUP_CATEGORY) return false
        val members = ItemGrouping.ungroup(widget, item)
        if (members.isEmpty()) return false
        var style = nextStyle(p)
        val widgets = p.widgets.toMutableMap()
        val made = members.map { m ->
            val s = style++
            widgets[s] = m.face
            UngroupedItem(s, m.large, m.small, m.aodLarge, m.aodSmall, m.hidden)
        }
        val next = p.copy(widgets = widgets, composition = p.composition.ungroup(id, made))
        commit(FaceComposer.compose(next), next)
        return true
    }

    private companion object {
        const val MAX_HISTORY = 60
        const val FIRST_STYLE = 10000
        const val DEFAULT_H = 0.1f
    }
}

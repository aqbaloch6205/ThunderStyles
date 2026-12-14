package com.thunder.styles.edit

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.thunder.lock.domain.model.FaceAlign
import com.thunder.styles.Motion
import com.thunder.styles.TabIcon
import com.thunder.styles.dp

/**
 * What the editor draws over the stage, in the look of the XMorphClock editor: a thin white frame with an L shaped resize
 * handle on the bottom-right corner, a small light remove button on the top-right corner, a dark align pill under the
 * item, faint outlines of the other items and the snap guides. Never takes touches itself: the stage asks [handleAt]
 * and [alignAt] for what is under the finger.
 */
internal class EditOverlay(ctx: Context) : View(ctx) {

    /** The clock view the rectangles belong to (their pixels are that view's own). */
    var clock: View? = null

    var selected: List<RectF> = emptyList()
        set(v) { field = v; invalidate() }

    /** Items picked for grouping. */
    var marked: List<RectF> = emptyList()
        set(v) { field = v; invalidate() }

    /** Faint outlines of the other items; the flag is true for an item that is hidden in this state (dashed). */
    var outlines: List<Pair<RectF, Boolean>> = emptyList()
        set(v) { field = v; invalidate() }

    var showGuides: Boolean = true
        set(v) { field = v; invalidate() }

    var guideX: Float? = null
        set(v) { field = v; invalidate() }

    var guideY: Float? = null
        set(v) { field = v; invalidate() }

    /** Alignment of the selected item; null hides the pill. */
    var align: FaceAlign? = null
        set(v) {
            field = v
            val show = v != null
            if (show) lastAlign = v
            if (show == pillOn) { invalidate(); return }
            pillOn = show
            pillAnim?.cancel()
            pillAnim = ValueAnimator.ofFloat(pill, if (show) 1f else 0f).apply {
                duration = 260
                interpolator = Motion.spring
                addUpdateListener { pill = it.animatedValue as Float; invalidate() }
                start()
            }
        }

    private var lastAlign: FaceAlign? = null
    private var pillOn = false
    private var pill = 0f
    private var pillAnim: ValueAnimator? = null
    private var pillRect: RectF? = null

    private val d = ctx.dp(1).toFloat()

    private val idle = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = 0x38FFFFFF }
    private val ghost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = d; color = 0x73FFFFFF
        pathEffect = DashPathEffect(floatArrayOf(4 * d, 4 * d), 0f)
    }
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = 0xE6FFFFFF.toInt() }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 5 * d; color = -1; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = ACCENT
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = d }

    private val icons = FaceAlign.entries.mapIndexed { i, _ -> com.thunder.styles.TabIcon(5 + i, d * 14f / 24f) }

    /** Selection frame (with its padding) in this view's pixels. */
    var box: RectF? = null
        private set

    private var removeRect: RectF? = null

    /** 1 = resize handle, 2 = remove button, 0 = neither: the body and the edges only move. */
    fun handleAt(rawX: Float, rawY: Float): Int {
        val b = box ?: return 0
        val at = IntArray(2)
        getLocationOnScreen(at)
        val s = (parent as View).scaleX
        val x = (rawX - at[0]) / s
        val y = (rawY - at[1]) / s
        removeRect?.let { r ->
            val slop = 4 * d
            if (x >= r.left - slop && x <= r.right + slop && y >= r.top - slop && y <= r.bottom + slop) return 2
        }
        // the grab zone shrinks with the item so the body of a small item stays a drag area
        val r = (context.dp(28) / s).coerceAtMost(0.3f * minOf(b.width(), b.height())).coerceAtLeast(context.dp(14) / s)
        return if (kotlin.math.hypot(x - (b.right - PAD * d), y - (b.bottom - PAD * d)) < r) 1 else 0
    }

    /** The align button under the finger, or null. */
    fun alignAt(rawX: Float, rawY: Float): FaceAlign? {
        val p = pillRect ?: return null
        if (pill < 0.5f || !pillOn) return null
        val at = IntArray(2)
        getLocationOnScreen(at)
        val s = (parent as View).scaleX
        val x = (rawX - at[0]) / s
        val y = (rawY - at[1]) / s
        if (x < p.left || x > p.right || y < p.top - 4 * d || y > p.bottom + 4 * d) return null
        val i = ((x - p.left - 2 * d) / (BUTTON * d)).toInt().coerceIn(0, FaceAlign.entries.lastIndex)
        return FaceAlign.entries[i]
    }

    private val origin = IntArray(2)
    private val mine = IntArray(2)

    override fun onDraw(canvas: Canvas) {
        val clk = clock ?: return
        clk.getLocationOnScreen(origin)
        getLocationOnScreen(mine)
        val s = (parent as View).scaleX
        val ox = (origin[0] - mine[0]) / s
        val oy = (origin[1] - mine[1]) / s
        box = null
        removeRect = null
        pillRect = null
        val pad = PAD * d
        val radius = RADIUS * d

        if (showGuides) outlines.forEach { (r, hidden) ->
            val w = r.width() + pad * 2
            val h = r.height() + pad * 2
            val c = minOf(radius, minOf(w, h) * 0.25f)
            canvas.drawRoundRect(r.left + ox - pad, r.top + oy - pad, r.right + ox + pad, r.bottom + oy + pad, c, c, if (hidden) ghost else idle)
        }
        marked.forEach { r -> canvas.drawRoundRect(r.left + ox - pad, r.top + oy - pad, r.right + ox + pad, r.bottom + oy + pad, radius, radius, mark) }

        selected.forEach { r ->
            val l = r.left + ox - pad
            val t = r.top + oy - pad
            val rr = r.right + ox + pad
            val b = r.bottom + oy + pad
            val corner = radius.coerceAtMost(minOf(rr - l, b - t) / 2f)
            canvas.drawRoundRect(l, t, rr, b, corner, corner, frame)
            box = RectF(l, t, rr, b)

            // L shaped handle hugging the bottom-right corner
            val reach = (3 * d).coerceAtMost(minOf(rr - l, b - t) / 2f - corner).coerceAtLeast(0f)
            val path = Path().apply {
                moveTo(rr, b - corner - reach)
                lineTo(rr, b - corner)
                arcTo(rr - corner * 2f, b - corner * 2f, rr, b, 0f, 90f, false)
                lineTo(rr - corner - reach, b)
            }
            canvas.drawPath(path, handlePaint)

            // remove button on the top-right corner
            val size = REMOVE * d
            val left = (rr - size * 0.8f).coerceAtMost(width - size - 6 * d).coerceAtLeast(6 * d)
            val top = (t - size * 0.2f).coerceAtLeast(6 * d)
            val rect = RectF(left, top, left + size, top + size)
            removeRect = rect
            fill.style = Paint.Style.FILL
            fill.color = 0xFFE9E9EB.toInt()
            canvas.drawRoundRect(rect, 7 * d, 7 * d, fill)
            line.color = 0xFF1C1C1E.toInt()
            line.strokeCap = Paint.Cap.ROUND
            line.strokeWidth = 2 * d
            canvas.drawLine(rect.centerX() - 4 * d, rect.centerY(), rect.centerX() + 4 * d, rect.centerY(), line)

            drawPill(canvas, (l + rr) / 2f, b)
        }

        if (showGuides) {
            line.strokeWidth = d
            line.color = ACCENT
            guideX?.let { canvas.drawLine(ox + it * clk.width, oy, ox + it * clk.width, oy + clk.height, line) }
            guideY?.let { canvas.drawLine(ox, oy + it * clk.width, ox + clk.width, oy + it * clk.width, line) }
        }
    }

    /** Dark pill with the three alignments; the current one sits in a lighter circle. */
    private fun drawPill(canvas: Canvas, centerX: Float, frameBottom: Float) {
        val current = lastAlign ?: return
        if (pill <= 0f) return
        val pw = (BUTTON * 3 + 4) * d
        val ph = (BUTTON + 4) * d
        val x = (centerX - pw / 2f).coerceAtMost(width - pw - 6 * d).coerceAtLeast(6 * d)
        val y = (frameBottom + 10 * d).coerceAtMost(height - ph - 6 * d).coerceAtLeast(6 * d)
        val rect = RectF(x, y, x + pw, y + ph)
        pillRect = rect
        val k = 0.6f + 0.4f * pill
        canvas.save()
        canvas.scale(k, k, rect.centerX(), rect.centerY())
        fill.style = Paint.Style.FILL
        fill.color = (((0.45f * 255) * pill).toInt() shl 24)
        canvas.drawRoundRect(rect, ph / 2, ph / 2, fill)
        FaceAlign.entries.forEachIndexed { i, a ->
            val cx = rect.left + 2 * d + BUTTON * d * (i + 0.5f)
            val cy = rect.centerY()
            if (a == current) {
                fill.color = (((0.22f * 255) * pill).toInt() shl 24) or 0xFFFFFF
                canvas.drawCircle(cx, cy, BUTTON * d / 2f, fill)
            }
            val icon = icons[i]
            icon.color(((((if (a == current) 1f else 0.6f) * 255) * pill).toInt() shl 24) or 0xFFFFFF)
            canvas.save()
            canvas.translate(cx - icon.intrinsicWidth / 2f, cy - icon.intrinsicHeight / 2f)
            icon.draw(canvas)
            canvas.restore()
        }
        canvas.restore()
    }

    private companion object {
        const val ACCENT = 0xFF4C6FFF.toInt()
        const val PAD = 6f
        const val RADIUS = 16f
        const val REMOVE = 22f
        const val BUTTON = 26f
    }
}

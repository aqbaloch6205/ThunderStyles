package com.thunder.styles.edit

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.thunder.styles.dp

/** Selection frame and snap guides drawn over the stage while editing. Never takes touches. */
internal class EditOverlay(ctx: Context) : View(ctx) {

    /** The clock view the rectangles belong to (their pixels are that view's own). */
    var clock: View? = null

    var selected: List<RectF> = emptyList()
        set(v) { field = v; invalidate() }

    /** Items picked for grouping. */
    var marked: List<RectF> = emptyList()
        set(v) { field = v; invalidate() }

    var guideX: Float? = null
        set(v) { field = v; invalidate() }

    var guideY: Float? = null
        set(v) { field = v; invalidate() }

    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ctx.dp(2).toFloat()
        color = ACCENT
    }
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1F4C6FFF }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ctx.dp(2).toFloat()
        color = 0xFFFFB020.toInt()
        pathEffect = DashPathEffect(floatArrayOf(ctx.dp(6).toFloat(), ctx.dp(4).toFloat()), 0f)
    }
    private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = ctx.dp(1).toFloat()
        color = 0xFFFF4DA6.toInt()
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; strokeCap = Paint.Cap.ROUND; setShadowLayer(8f, 0f, 2f, 0x66000000) }
    /** Selection frame in this view's pixels. */
    var box: RectF? = null
        private set

    /** 1 = resize knob (the arc on the bottom-right corner), 2 = remove button, 0 = neither: edges and body only move. */
    fun handleAt(rawX: Float, rawY: Float): Int {
        val b = box ?: return 0
        val at = IntArray(2)
        getLocationOnScreen(at)
        val s = (parent as View).scaleX
        val x = (rawX - at[0]) / s
        val y = (rawY - at[1]) / s
        val d = context.dp(1).toFloat()
        // only the knob itself grabs; the zone shrinks with the item so the body of a small item stays a drag area
        val r = (context.dp(18) / s).coerceAtMost(0.3f * minOf(b.width(), b.height())).coerceAtLeast(context.dp(12) / s)
        return when {
            kotlin.math.hypot(x - (b.right - 4 * d), y - (b.bottom - 4 * d)) < r -> 1
            kotlin.math.hypot(x - b.right, y - b.top) < r -> 2
            else -> 0
        }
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
        val pad = context.dp(6).toFloat()
        val radius = context.dp(8).toFloat()
        marked.forEach { r -> canvas.drawRoundRect(r.left + ox - pad, r.top + oy - pad, r.right + ox + pad, r.bottom + oy + pad, radius, radius, mark) }
        selected.forEach { r ->
            val l = r.left + ox - pad
            val t = r.top + oy - pad
            val rr = r.right + ox + pad
            val b = r.bottom + oy + pad
            canvas.drawRoundRect(l, t, rr, b, radius, radius, tint)
            canvas.drawRoundRect(l, t, rr, b, radius, radius, frame)
            box = RectF(l, t, rr, b)
            val d = context.dp(1).toFloat()
            knob.style = Paint.Style.STROKE
            knob.strokeWidth = 6 * d
            canvas.drawArc(rr - 28 * d, b - 28 * d, rr + 2 * d, b + 2 * d, 0f, 90f, false, knob)
            knob.style = Paint.Style.FILL
            canvas.drawCircle(rr, t, 13 * d, knob)
            canvas.drawRect(rr - 6 * d, t - d, rr + 6 * d, t + d, frame)
        }
        guideX?.let { canvas.drawLine(ox + it * clk.width, oy, ox + it * clk.width, oy + clk.height, guide) }
        guideY?.let { canvas.drawLine(ox, oy + it * clk.width, ox + clk.width, oy + it * clk.width, guide) }
    }

    private companion object {
        const val ACCENT = 0xFF4C6FFF.toInt()
    }
}

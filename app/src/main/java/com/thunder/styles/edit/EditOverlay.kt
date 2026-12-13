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
    private val origin = IntArray(2)
    private val mine = IntArray(2)

    override fun onDraw(canvas: Canvas) {
        val clk = clock ?: return
        clk.getLocationOnScreen(origin)
        getLocationOnScreen(mine)
        val ox = (origin[0] - mine[0]).toFloat()
        val oy = (origin[1] - mine[1]).toFloat()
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
        }
        guideX?.let { canvas.drawLine(ox + it * clk.width, oy, ox + it * clk.width, oy + clk.height, guide) }
        guideY?.let { canvas.drawLine(ox, oy + it * clk.width, ox + clk.width, oy + it * clk.width, guide) }
    }

    private companion object {
        const val ACCENT = 0xFF4C6FFF.toInt()
    }
}

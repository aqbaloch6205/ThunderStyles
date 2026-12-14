package com.thunder.styles

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/** Line icons for the editor's top bar: 0 cross, 1 guides, 2 guides off, 3 undo, 4 redo, 5 fullscreen, 6 exit fullscreen, 7 check. */
internal class BarIcon(kind: Int, private val d: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }

    var kind: Int = kind
        set(v) { field = v; invalidateSelf() }

    init { setBounds(0, 0, intrinsicWidth, intrinsicHeight) }

    fun color(c: Int) { p.color = c; invalidateSelf() }

    override fun draw(canvas: Canvas) {
        val path = Path()
        when (kind) {
            0 -> { path.moveTo(6f, 6f); path.lineTo(18f, 18f); path.moveTo(18f, 6f); path.lineTo(6f, 18f) }
            1, 2 -> {
                path.addRoundRect(4f, 4f, 20f, 20f, 3f, 3f, Path.Direction.CW)
                path.moveTo(9.3f, 4f); path.lineTo(9.3f, 20f)
                path.moveTo(14.7f, 4f); path.lineTo(14.7f, 20f)
                path.moveTo(4f, 9.3f); path.lineTo(20f, 9.3f)
                path.moveTo(4f, 14.7f); path.lineTo(20f, 14.7f)
                if (kind == 2) { path.moveTo(3f, 21f); path.lineTo(21f, 3f) }
            }
            3, 4 -> {
                val m = if (kind == 4) -1f else 1f
                val x = { v: Float -> if (kind == 4) 24f - v else v }
                path.moveTo(x(9f), 6f); path.lineTo(x(5f), 10f); path.lineTo(x(9f), 14f)
                path.moveTo(x(5f), 10f); path.lineTo(x(14f), 10f)
                path.cubicTo(x(18f), 10f, x(19.5f), 12f, x(19.5f), 14.5f)
                path.cubicTo(x(19.5f), 17f, x(17.5f), 19f, x(14f), 19f)
                path.lineTo(x(10f), 19f)
                if (m < 0) Unit
            }
            5 -> {
                path.moveTo(4f, 9f); path.lineTo(4f, 4f); path.lineTo(9f, 4f)
                path.moveTo(15f, 4f); path.lineTo(20f, 4f); path.lineTo(20f, 9f)
                path.moveTo(20f, 15f); path.lineTo(20f, 20f); path.lineTo(15f, 20f)
                path.moveTo(9f, 20f); path.lineTo(4f, 20f); path.lineTo(4f, 15f)
            }
            6 -> {
                path.moveTo(9f, 4f); path.lineTo(9f, 9f); path.lineTo(4f, 9f)
                path.moveTo(15f, 4f); path.lineTo(15f, 9f); path.lineTo(20f, 9f)
                path.moveTo(20f, 15f); path.lineTo(15f, 15f); path.lineTo(15f, 20f)
                path.moveTo(4f, 15f); path.lineTo(9f, 15f); path.lineTo(9f, 20f)
            }
            else -> { path.moveTo(5f, 12.5f); path.lineTo(10f, 17.5f); path.lineTo(19f, 7f) }
        }
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(d, d)
        p.strokeWidth = 2f
        canvas.drawPath(path, p)
        canvas.restore()
    }

    override fun getIntrinsicWidth() = (24 * d).toInt()
    override fun getIntrinsicHeight() = (24 * d).toInt()
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { p.colorFilter = filter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

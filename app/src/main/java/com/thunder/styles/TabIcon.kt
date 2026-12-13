package com.thunder.styles

import android.graphics.*
import android.graphics.drawable.Drawable

/** Line icons for the editor tabs: 0 style, 1 colour, 2 size, 3 wallpaper, 4 edit. */
internal class TabIcon(private val kind: Int, private val d: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * d
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }

    init { setBounds(0, 0, getIntrinsicWidth(), getIntrinsicHeight()) }

    fun color(c: Int) { p.color = c; invalidateSelf() }

    override fun draw(canvas: Canvas) {
        val path = Path()
        when (kind) {
            0 -> for (x in 0..1) for (y in 0..1) path.addRoundRect(3f + x * 10, 3f + y * 10, 11f + x * 10, 11f + y * 10, 2f, 2f, Path.Direction.CW)
            1 -> { path.moveTo(12f, 3f); path.cubicTo(12f, 3f, 19f, 10f, 19f, 15f); path.arcTo(5f, 8f, 19f, 22f, 0f, 180f, false); path.cubicTo(5f, 10f, 12f, 3f, 12f, 3f) }
            2 -> { path.moveTo(5f, 19f); path.lineTo(19f, 5f); path.moveTo(11f, 5f); path.lineTo(19f, 5f); path.lineTo(19f, 13f); path.moveTo(5f, 11f); path.lineTo(5f, 19f); path.lineTo(13f, 19f) }
            3 -> { path.addRoundRect(3f, 4f, 21f, 20f, 3f, 3f, Path.Direction.CW); path.moveTo(4f, 17f); path.lineTo(10f, 11f); path.lineTo(14f, 15f); path.lineTo(17f, 12f); path.lineTo(20f, 15f) }
            5 -> alignLines(path, 4f, false)
            6 -> alignLines(path, 12f, true)
            7 -> alignLines(path, 20f, false, true)
            else -> { path.moveTo(4f, 20f); path.lineTo(5f, 15f); path.lineTo(16f, 4f); path.lineTo(20f, 8f); path.lineTo(9f, 19f); path.close() }
        }
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(d, d)
        val width = p.strokeWidth
        p.strokeWidth = 2f
        canvas.drawPath(path, p)
        p.strokeWidth = width
        canvas.restore()
    }

    /** Four text lines of alternating length, hanging from the left, centred, or hanging from the right. */
    private fun alignLines(path: Path, anchor: Float, centred: Boolean, right: Boolean = false) {
        listOf(5f to 16f, 10f to 10f, 15f to 16f, 20f to 10f).forEach { (y, len) ->
            val l = if (centred) anchor - len / 2 else if (right) anchor - len else anchor
            path.moveTo(l, y); path.lineTo(l + len, y)
        }
    }

    override fun getIntrinsicWidth() = (24 * d).toInt()
    override fun getIntrinsicHeight() = (24 * d).toInt()
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { p.colorFilter = filter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

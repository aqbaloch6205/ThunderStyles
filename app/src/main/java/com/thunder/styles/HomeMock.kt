package com.thunder.styles

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** A Home screen sketch (icon grid, search pill, dock) drawn over a wallpaper, for the editor and the saved screen cards. */
internal class HomeMock(c: Context) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val padX = w * 0.08f
        val cell = (w - padX * 2) / 4f
        val icon = cell * 0.62f
        paint.color = 0x59FFFFFF
        for (row in 0 until 5) for (col in 0 until 4) {
            val cx = padX + cell * (col + 0.5f)
            val top = h * 0.13f + cell * 1.2f * row
            box.set(cx - icon / 2, top, cx + icon / 2, top + icon)
            canvas.drawRoundRect(box, icon * 0.3f, icon * 0.3f, paint)
        }
        paint.color = 0x40FFFFFF
        box.set(w * 0.16f, h * 0.775f, w * 0.84f, h * 0.775f + icon * 0.62f)
        canvas.drawRoundRect(box, icon * 0.31f, icon * 0.31f, paint)
        paint.color = 0x4DFFFFFF
        box.set(w * 0.06f, h * 0.87f, w * 0.94f, h * 0.87f + icon * 1.12f)
        canvas.drawRoundRect(box, icon * 0.4f, icon * 0.4f, paint)
        paint.color = 0x73FFFFFF
        for (k in 0 until 4) {
            val cx = padX + cell * (k + 0.5f)
            val top = h * 0.87f + icon * 0.28f
            box.set(cx - icon / 2, top, cx + icon / 2, top + icon * 0.56f)
            canvas.drawRoundRect(box, icon * 0.2f, icon * 0.2f, paint)
        }
    }
}

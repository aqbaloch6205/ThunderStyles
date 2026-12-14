package com.thunder.styles

import android.view.ViewGroup

internal class FitFace(ctx: android.content.Context, private val fixedHeight: Int) : ViewGroup(ctx) {
    /** Width the lock screen gives the clock; 0 means fit it into this box. */
    var lockWidth = 0
        set(v) { if (field != v) { field = v; requestLayout() } }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val child = getChildAt(0)
        child.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        if (lockWidth > 0) child.measure(MeasureSpec.makeMeasureSpec(lockWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        val natural = child.measuredHeight
        if (lockWidth == 0 && natural > fixedHeight && natural > 0) {
            val fitted = (width.toFloat() * fixedHeight / natural).toInt().coerceAtLeast(1)
            child.measure(MeasureSpec.makeMeasureSpec(fitted, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        }
        setMeasuredDimension(width, fixedHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val child = getChildAt(0)
        val left = (r - l - child.measuredWidth) / 2
        val top = ((b - t - child.measuredHeight) / 2).coerceAtLeast(0)
        child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
    }
}

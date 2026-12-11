package com.thunder.styles

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.LinearLayout

/**
 * Frosted glass over a live picture. Blurs [source] (the picture behind it) through a RenderNode with a little extra
 * colour (vibrancy), then lays a tint, a top sheen and a rim over it.
 *
 * The glass has a tone: 0 = dark glass (white content), 1 = light glass (dark content). The screen picks the tone from the
 * brightness of the picture behind the glass, so text stays readable on both bright and dark wallpapers.
 */
internal class GlassBox(ctx: Context, cornerDp: Int, private val source: View) : LinearLayout(ctx) {
    private val corner = ctx.dp(cornerDp).toFloat()
    private val node = RenderNode("glassbox").apply {
        val vivid = ColorMatrix().apply { setSaturation(1.55f) }
        setRenderEffect(
            RenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(vivid),
                RenderEffect.createBlurEffect(46f, 46f, Shader.TileMode.CLAMP)
            )
        )
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private var toneAnim: ValueAnimator? = null

    /** 0 = dark glass, 1 = light glass. */
    var tone = 0f
        private set

    /** Called every time the tone changes, so the content colours can follow. */
    var onTone: ((Float) -> Unit)? = null

    init {
        setWillNotDraw(false)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                o.setRoundRect(0, 0, v.width, v.height, corner)
            }
        }
    }

    fun toneTo(t: Float, animate: Boolean) {
        toneAnim?.cancel()
        toneAnim = null
        if (!animate || t == tone) { setToneNow(t); return }
        toneAnim = ValueAnimator.ofFloat(tone, t).apply {
            duration = 340
            interpolator = Motion.standard
            addUpdateListener { setToneNow(it.animatedValue as Float) }
            start()
        }
    }

    private fun setToneNow(t: Float) {
        tone = t
        onTone?.invoke(t)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!canvas.isHardwareAccelerated || width == 0 || height == 0) return
        node.setPosition(0, 0, width, height)
        val rec = node.beginRecording()
        try {
            rec.translate(-x, -y)
            source.draw(rec)
        } finally {
            node.endRecording()
        }
        canvas.drawRenderNode(node)

        val t = tone
        // dark glass: deep blue-black at ~60 %; light glass: milky white at ~70 %. Both are strong enough to hold the text.
        canvas.drawColor(blend(Color.argb(152, 12, 14, 24), Color.argb(178, 255, 255, 255), t))

        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        rect.set(0f, 0f, w, h)
        sheenPaint.shader = LinearGradient(
            0f, 0f, 0f, minOf(h * 0.55f, 44f * d),
            blend(Color.argb(44, 255, 255, 255), Color.argb(150, 255, 255, 255), t), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, corner, corner, sheenPaint)

        rimPaint.strokeWidth = d
        rimPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                blend(Color.argb(96, 255, 255, 255), Color.argb(255, 255, 255, 255), t),
                blend(Color.argb(16, 255, 255, 255), Color.argb(120, 255, 255, 255), t),
                blend(Color.argb(40, 255, 255, 255), Color.argb(190, 255, 255, 255), t)
            ),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        rect.set(d / 2, d / 2, w - d / 2, h - d / 2)
        canvas.drawRoundRect(rect, corner - d / 2, corner - d / 2, rimPaint)
    }
}

/**
 * Clean OEM card for list sections: flat solid fill, big radius, no gradient, sheen or rim
 * (white on the light grey page, dark grey on black). [tint] / [tintAmt] are kept for call sites but ignored.
 */
internal class FrostDrawable(
    ctx: Context,
    night: Boolean,
    radiusDp: Int,
    @Suppress("UNUSED_PARAMETER") tint: Int = 0,
    @Suppress("UNUSED_PARAMETER") tintAmt: Float = 0f
) : Drawable() {
    private val radius = ctx.dp(radiusDp).toFloat()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pal(night).card }
    private val rect = RectF()

    override fun draw(c: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val r = minOf(radius, b.width() / 2f, b.height() / 2f)
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        c.drawRoundRect(rect, r, r, fill)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Page background: flat, clean OEM colour (no gradient). Kept as a view so the screens need no other change. */
internal class Aurora(ctx: Context, night: Boolean) : View(ctx) {
    init { setBackgroundColor(Pal(night).bg) }
}

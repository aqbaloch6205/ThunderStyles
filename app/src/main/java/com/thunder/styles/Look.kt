package com.thunder.styles

import android.graphics.Bitmap
import android.graphics.Color
import android.view.animation.PathInterpolator

/** Motion curves shared by every screen, so the whole app moves the same way. */
internal object Motion {
    /** Fast start, long soft landing: the "fluid" feel of OEM page and sheet motion. */
    val fluid = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    /** Material emphasized-decelerate: used for page transitions. */
    val emphasized = PathInterpolator(0.2f, 0f, 0f, 1f)

    /** Gentle ease in/out for colour and tone changes. */
    val standard = PathInterpolator(0.4f, 0f, 0.2f, 1f)

    /** iOS style settle: arrives fast, one small overshoot (about 5 %), then rests. Used for swipes and snaps. */
    val spring: android.view.animation.Interpolator = Spring(6.5f, 7f)

    /** Livelier spring (about 17 % overshoot) for things that pop in. */
    val bounce: android.view.animation.Interpolator = Spring(5f, 9f)
}

/** Damped spring: x(t) = 1 - e^(-zw t) (cos(wd t) + zw/wd sin(wd t)). */
internal class Spring(private val zw: Float, private val wd: Float) : android.view.animation.Interpolator {
    override fun getInterpolation(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val decay = Math.exp((-zw * t).toDouble())
        return (1.0 - decay * (Math.cos((wd * t).toDouble()) + zw / wd * Math.sin((wd * t).toDouble()))).toFloat()
    }
}

/** iOS rubber band: the further past the end, the more the finger has to pull. [d] is the most it can stretch. */
internal fun rubber(x: Float, d: Float = 0.6f): Float = (1f - 1f / (x * 0.55f / d + 1f)) * d

/**
 * Colours of the content that sits on frosted glass.
 * [t] is the glass tone: 0 = dark glass (white content), 1 = light glass (dark content).
 * The glass picks its tone from the picture behind it, so text always has contrast.
 */
internal object Tone {
    fun text(t: Float): Int = blend(0xFFFFFFFF.toInt(), 0xFF101218.toInt(), t)
    fun sub(t: Float): Int = blend(0xDBFFFFFF.toInt(), 0xFF434A5C.toInt(), t)

    /** Track of a segment / idle pill. */
    fun track(t: Float): Int = blend(0x3DFFFFFF, 0x1C000000, t)

    /** Inner frosted section inside the glass (e.g. the auto light / dark row). */
    fun section(t: Float): Int = blend(0x1FFFFFFF, 0x66FFFFFF, t)

    fun switchOff(t: Float): Int = blend(0x66FFFFFF, 0x40000000, t)
}

/** Average luminance (0..1) of a few regions of a picture. */
internal class Lumas(
    /** Behind the status bar. */
    val top: Float,
    /** Behind the back button. */
    val topLeft: Float,
    /** Behind the bottom panel. */
    val bottom: Float,
    /** Behind the navigation bar. */
    val nav: Float
)

internal object Luma {
    /** Samples a 12 x 12 grid inside the region (fractions of the picture); needs a software bitmap. */
    fun region(b: Bitmap, l: Float, t: Float, r: Float, bt: Float): Float {
        val n = 12
        var sum = 0f
        for (iy in 0 until n) {
            for (ix in 0 until n) {
                val x = ((l + (r - l) * (ix + 0.5f) / n) * (b.width - 1)).toInt().coerceIn(0, b.width - 1)
                val y = ((t + (bt - t) * (iy + 0.5f) / n) * (b.height - 1)).toInt().coerceIn(0, b.height - 1)
                val c = b.getPixel(x, y)
                sum += (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
            }
        }
        return sum / (n * n)
    }

    fun of(b: Bitmap): Lumas = Lumas(
        top = region(b, 0f, 0f, 1f, 0.05f),
        topLeft = region(b, 0f, 0.02f, 0.25f, 0.11f),
        bottom = region(b, 0f, 0.56f, 1f, 1f),
        nav = region(b, 0.3f, 0.965f, 0.7f, 1f)
    )

    /** 1 = use light glass (dark text), 0 = dark glass (white text). */
    fun tone(luma: Float): Float = if (luma > 0.5f) 1f else 0f
}

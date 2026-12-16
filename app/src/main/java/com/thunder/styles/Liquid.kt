package com.thunder.styles

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.view.Choreographer
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/** Damped spring, same maths as Compose's spring(dampingRatio, stiffness). */
internal class Spring1(initial: Float, private val k: Float, private val zeta: Float) {
    var value = initial
    var vel = 0f
    var target = initial

    fun step(dt: Float) {
        val c = 2f * zeta * sqrt(k)
        var left = dt
        while (left > 0f) {
            val s = min(left, 1f / 240f)
            vel += (-k * (value - target) - c * vel) * s
            value += vel * s
            left -= s
        }
    }

    fun snap(v: Float) { value = v; target = v; vel = 0f }
    fun settled(eps: Float) = abs(value - target) < eps && abs(vel) < eps * 50f
}

/**
 * Port of Lock Styles' DampedDragAnimation: the value follows its target on a stiff spring, the thumb swells to
 * [pressedScale] on a softer, bouncier spring while it is held, and a smoothed velocity squashes / stretches it.
 */
internal class DampedDrag(
    private val view: View,
    initial: Float,
    private val lo: Float,
    private val hi: Float,
    private val pressedScale: Float
) {
    private val range get() = (hi - lo).coerceAtLeast(0.001f)
    private val valueS = Spring1(initial, 1000f, 1f)
    private val velS = Spring1(0f, 300f, 0.5f)
    private val pressS = Spring1(0f, 1000f, 1f)
    private val sxS = Spring1(1f, 250f, 0.6f)
    private val syS = Spring1(1f, 250f, 0.7f)
    private val extra = ArrayList<Spring1>()
    private var releasing = false
    private var last = 0L
    private var running = false
    var onFrame: (() -> Unit)? = null

    val value get() = valueS.value
    val target get() = valueS.target
    val progress get() = (valueS.value - lo) / range
    val press get() = pressS.value.coerceIn(0f, 1f)
    val scaleX get() = sxS.value
    val scaleY get() = syS.value
    val velocity get() = velS.value

    fun add(s: Spring1) { extra.add(s) }

    private val cb = Choreographer.FrameCallback { t ->
        val dt = if (last == 0L) 1f / 60f else ((t - last) / 1e9f).coerceIn(0f, 0.05f)
        last = t
        running = false
        step(dt)
        onFrame?.invoke()
        view.invalidate()
        if (!settled()) kick() else last = 0L
    }

    fun kick() {
        if (running) return
        running = true
        Choreographer.getInstance().postFrameCallback(cb)
    }

    fun stop() {
        running = false
        last = 0L
        Choreographer.getInstance().removeFrameCallback(cb)
    }

    private fun step(dt: Float) {
        valueS.step(dt)
        velS.target = valueS.vel / range
        velS.step(dt)
        pressS.step(dt); sxS.step(dt); syS.step(dt)
        extra.forEach { it.step(dt) }
        if (releasing && abs(valueS.value - valueS.target) < range * 0.025f) {
            releasing = false
            pressS.target = 0f; sxS.target = 1f; syS.target = 1f
        }
    }

    private fun settled() = !releasing && valueS.settled(range * 0.001f) && velS.settled(0.005f) &&
        pressS.settled(0.001f) && sxS.settled(0.001f) && syS.settled(0.001f) && extra.all { it.settled(0.5f) }

    fun press() {
        releasing = false
        pressS.target = 1f; sxS.target = pressedScale; syS.target = pressedScale
        kick()
    }

    fun release() { releasing = true; kick() }

    fun setTarget(v: Float) {
        val t = v.coerceIn(lo, hi)
        if (t != valueS.target) { valueS.target = t; kick() }
    }

    fun animateTo(v: Float) { press(); valueS.target = v.coerceIn(lo, hi); release() }

    fun snap(v: Float) {
        valueS.snap(v.coerceIn(lo, hi)); velS.snap(0f)
        view.invalidate()
    }
}

private const val LIQUID_LENS = """
uniform shader img;
uniform float2 size;
uniform float band;
uniform float amount;
uniform float chroma;
half4 main(float2 p) {
    float2 c = size * 0.5;
    float r = c.y;
    float2 q = p - c;
    float2 h = float2(sign(q.x) * max(abs(q.x) - (c.x - r), 0.0), q.y);
    float len = max(length(h), 0.001);
    float edge = r - len;
    float t = clamp(1.0 - edge / max(band, 0.001), 0.0, 1.0);
    float disp = amount * t * t;
    float2 dir = h / len;
    half4 g = img.eval(p - dir * disp);
    if (chroma < 0.5) return g;
    half4 rr = img.eval(p - dir * disp * 0.92);
    half4 bb = img.eval(p - dir * disp * 1.08);
    return half4(rr.r, g.g, bb.b, max(max(rr.a, g.a), bb.a));
}
"""

/** Lock Styles' lens(refractionHeight, refractionAmount, chromaticAberration) on a capsule. */
internal class LiquidLens {
    private val node = RenderNode("liquidLens")
    private val shader = RuntimeShader(LIQUID_LENS)
    private val clip = Path()

    fun draw(canvas: Canvas, r: RectF, band: Float, amount: Float, chroma: Boolean, content: (Canvas) -> Unit) {
        val w = r.width().toInt()
        val h = r.height().toInt()
        if (w <= 0 || h <= 0 || !canvas.isHardwareAccelerated) return
        node.setPosition(0, 0, w, h)
        shader.setFloatUniform("size", w.toFloat(), h.toFloat())
        shader.setFloatUniform("band", band)
        shader.setFloatUniform("amount", amount)
        shader.setFloatUniform("chroma", if (chroma) 1f else 0f)
        node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "img"))
        val c = node.beginRecording()
        c.translate(-r.left, -r.top)
        content(c)
        node.endRecording()
        clip.rewind()
        clip.addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        canvas.translate(r.left, r.top)
        canvas.drawRenderNode(node)
        canvas.restore()
    }

    /** Clips the lens area out, so what is drawn next leaves it empty. */
    fun cut(canvas: Canvas, r: RectF) {
        clip.rewind()
        clip.addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW)
        canvas.clipOutPath(clip)
    }
}

private val shadowClip = Path()

/** Soft dark glow just inside the edge (Lock Styles' InnerShadow). */
internal fun Canvas.innerShadow(r: RectF, radius: Float, alpha: Float, p: Paint) {
    if (alpha <= 0.01f || radius <= 0.5f) return
    shadowClip.rewind()
    shadowClip.addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW)
    save()
    clipPath(shadowClip)
    p.style = Paint.Style.STROKE
    p.shader = null
    p.strokeWidth = radius * 2
    p.color = Color.argb((255 * 0.22f * alpha).toInt().coerceIn(0, 255), 0, 0, 0)
    p.maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
    drawRoundRect(r, r.height() / 2, r.height() / 2, p)
    p.maskFilter = null
    p.style = Paint.Style.FILL
    restore()
}

/** Bright rim (Highlight) drawn with [alpha]. */
internal fun Canvas.rim(r: RectF, alpha: Float, p: Paint, d: Float) {
    if (alpha <= 0.01f) return
    val s = saveLayerAlpha(r.left - 4 * d, r.top - 4 * d, r.right + 4 * d, r.bottom + 4 * d, (255 * alpha).toInt().coerceIn(0, 255))
    glass(r, p, 0, d)
    restoreToCount(s)
}

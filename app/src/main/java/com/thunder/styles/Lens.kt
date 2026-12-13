package com.thunder.styles

import android.graphics.*

private const val LENS = """
uniform shader img;
uniform float2 size;
half4 main(float2 p) {
    float2 c = size * 0.5;
    float r = c.y;
    float2 q = p - c;
    float2 h = float2(sign(q.x) * max(abs(q.x) - (c.x - r), 0.0), q.y);
    float e = clamp(length(h) / r, 0.0, 1.0);
    float2 o = h / max(length(h), 0.001) * pow(e, 3.0) * r * 0.55;
    half4 g = img.eval(p - o);
    g.r = img.eval(p - o * 1.18).r;
    g.b = img.eval(p - o * 0.82).b;
    return g;
}
"""

/** Refracts whatever [content] draws under the pill [r], with a little colour fringing at the rim. */
internal class Lens {
    private val node = RenderNode("lens")
    private val shader = RuntimeShader(LENS)
    private val clip = Path()

    fun draw(canvas: Canvas, r: RectF, content: (Canvas) -> Unit) {
        if (!canvas.isHardwareAccelerated) return content(canvas)
        val w = r.width().toInt()
        val h = r.height().toInt()
        if (w <= 0 || h <= 0) return
        node.setPosition(0, 0, w, h)
        shader.setFloatUniform("size", w.toFloat(), h.toFloat())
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

    /** The area the lens covers, so the flat copy underneath can be cut out. */
    fun cut(canvas: Canvas, r: RectF) {
        clip.rewind()
        clip.addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW)
        canvas.clipOutPath(clip)
    }
}

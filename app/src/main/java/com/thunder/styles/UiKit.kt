package com.thunder.styles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.LruCache
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import android.graphics.LinearGradient
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import java.util.concurrent.Executors

/** Small decoded copies of the wallpapers for the grid (1080 px / 8 = 135 px wide). */
internal object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    fun get(path: String): Bitmap? = cache.get(path)

    fun load(f: File, cb: (Bitmap) -> Unit) {
        pool.execute {
            val o = BitmapFactory.Options().apply { inSampleSize = 4 }
            val b = try { BitmapFactory.decodeFile(f.path, o) } catch (t: Throwable) { null }
            if (b != null) {
                cache.put(f.path, b)
                main.post { cb(b) }
            }
        }
    }
}

/** Rounded picture with the wallpaper's 1080:2460 shape. */
internal class Poster(ctx: Context) : ImageView(ctx) {
    init {
        scaleType = ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                o.setRoundRect(0, 0, v.width, v.height, v.context.dp(16).toFloat())
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (w * 2460f / 1080f).toInt())
    }
}

/** Grid cell: poster + name + category. */
internal class Tile(ctx: Context, private val pal: Pal, private val showSub: Boolean = true) : LinearLayout(ctx) {
    private val poster = Poster(ctx)
    private val title = TextView(ctx)
    private val sub = TextView(ctx)

    init {
        orientation = VERTICAL
        addView(poster, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        title.apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(context.dp(2), context.dp(8), 0, 0)
        }
        sub.apply {
            textSize = 11f
            setTextColor(pal.sub)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(context.dp(2), 0, 0, 0)
        }
        addView(title)
        addView(sub)
    }

    fun bind(d: Design, night: Boolean) {
        title.text = d.title
        sub.text = d.categoryTitle
        sub.visibility = if (showSub) View.VISIBLE else View.GONE
        val f = d.file(night)
        if (f == null) {
            poster.tag = null
            poster.setImageDrawable(ColorDrawable(pal.chip))
            return
        }
        val key = f.path
        poster.tag = key
        val hit = Thumbs.get(key)
        if (hit != null) {
            poster.setImageBitmap(hit)
        } else {
            poster.setImageDrawable(ColorDrawable(pal.chip))
            Thumbs.load(f) { bmp -> if (poster.tag == key) poster.setImageBitmap(bmp) }
        }
    }
}

/** Pill segment: tabs, Light / Dark. */
internal class Segment(
    ctx: Context,
    private val labels: List<String>,
    private val pal: Pal,
    private val fill: Boolean = true,
    private val track: Int = pal.chip,
    private val onPick: (Int) -> Unit
) : LinearLayout(ctx) {
    private val items = ArrayList<TextView>()
    var index: Int = 0
        private set

    init {
        orientation = HORIZONTAL
        background = ctx.rounded(track, 100)
        setPadding(ctx.dp(3), ctx.dp(3), ctx.dp(3), ctx.dp(3))
        labels.forEachIndexed { i, s ->
            val t = TextView(ctx).apply {
                text = s
                textSize = 13f
                maxLines = 1
                setSingleLine()
                gravity = android.view.Gravity.CENTER
                setPadding(ctx.dp(16), ctx.dp(8), ctx.dp(16), ctx.dp(8))
                setOnClickListener { select(i, true) }
            }
            if (fill) addView(t, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            else addView(t, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            items.add(t)
        }
        select(0, false)
    }

    fun select(i: Int, notify: Boolean) {
        index = i
        items.forEachIndexed { j, t ->
            t.background = if (j == i) context.rounded(pal.accent, 100) else null
            t.setTextColor(if (j == i) Color.WHITE else pal.sub)
        }
        if (notify) onPick(i)
    }
}

/** Small press-down scale, for cards. */
@android.annotation.SuppressLint("ClickableViewAccessibility")
internal fun View.pressScale() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }
        false
    }
}

internal fun loadThumb(iv: ImageView, f: File?, placeholder: Int) {
    if (f == null) { iv.tag = null; iv.setImageDrawable(ColorDrawable(placeholder)); return }
    val key = f.path
    iv.tag = key
    val hit = Thumbs.get(key)
    if (hit != null) iv.setImageBitmap(hit)
    else {
        iv.setImageDrawable(ColorDrawable(placeholder))
        Thumbs.load(f) { bmp -> if (iv.tag == key) iv.setImageBitmap(bmp) }
    }
}

/** Line icons drawn in a 24 x 24 box (no emoji, no assets): same weight everywhere. */
internal class Glyph(ctx: Context, private val kind: String, tint: Int = Color.WHITE) : View(ctx) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = tint; strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = tint }
    private val r = RectF()

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 24f
        c.save()
        c.translate((width - 24 * s) / 2f, (height - 24 * s) / 2f)
        c.scale(s, s)
        when (kind) {
            "back" -> {
                // bounding box is centred on (12, 12), so it sits in the middle of its circle
                line.strokeWidth = 2.3f
                val p = Path().apply { moveTo(15f, 5.5f); lineTo(9f, 12f); lineTo(15f, 18.5f) }
                c.drawPath(p, line)
            }
            "image" -> {
                c.drawRoundRect(3f, 4f, 21f, 20f, 3.5f, 3.5f, line)
                c.drawCircle(8.5f, 9.5f, 1.8f, solid)
                val p = Path().apply { moveTo(3.5f, 17f); lineTo(9f, 12f); lineTo(13f, 16f); lineTo(15.5f, 13.5f); lineTo(20.5f, 18f) }
                c.drawPath(p, line)
            }
            "lock" -> {
                c.drawRoundRect(5f, 10.5f, 19f, 21f, 3.5f, 3.5f, line)
                r.set(8f, 3.5f, 16f, 11.5f)
                c.drawArc(r, 180f, 180f, false, line)
                c.drawLine(8f, 7.5f, 8f, 10.5f, line)
                c.drawLine(16f, 7.5f, 16f, 10.5f, line)
                c.drawCircle(12f, 15.7f, 1.2f, solid)
            }
            "finger" -> {
                for (rad in floatArrayOf(3f, 6f, 9f)) {
                    r.set(12f - rad, 13f - rad, 12f + rad, 13f + rad)
                    c.drawArc(r, 195f, 150f, false, line)
                }
                c.drawLine(12f, 11f, 12f, 20f, line)
                c.drawLine(8.5f, 15f, 8.5f, 19f, line)
                c.drawLine(15.5f, 15f, 15.5f, 18f, line)
            }
            "bell" -> {
                r.set(6.5f, 4f, 17.5f, 15f)
                c.drawArc(r, 180f, 180f, false, line)
                c.drawLine(6.5f, 9.5f, 6.5f, 16f, line)
                c.drawLine(17.5f, 9.5f, 17.5f, 16f, line)
                c.drawLine(4.5f, 16.5f, 19.5f, 16.5f, line)
                r.set(10f, 17.5f, 14f, 21.5f)
                c.drawArc(r, 0f, 180f, false, line)
            }
            "music" -> {
                c.drawCircle(8f, 18f, 3f, solid)
                c.drawCircle(17f, 16f, 3f, solid)
                c.drawLine(11f, 18f, 11f, 5.5f, line)
                c.drawLine(20f, 16f, 20f, 3.5f, line)
                c.drawLine(11f, 5.5f, 20f, 3.5f, line)
            }
            "sun" -> {
                c.drawCircle(12f, 12f, 4.2f, line)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val cs = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat()
                    c.drawLine(12f + cs * 7.2f, 12f + sn * 7.2f, 12f + cs * 9.6f, 12f + sn * 9.6f, line)
                }
            }
            "clock" -> {
                c.drawCircle(12f, 12f, 9f, line)
                c.drawLine(12f, 12f, 12f, 6.5f, line)
                c.drawLine(12f, 12f, 16f, 14.2f, line)
            }
            "glass" -> {
                c.drawRoundRect(3.5f, 3.5f, 15f, 15f, 4f, 4f, line)
                c.drawRoundRect(9f, 9f, 20.5f, 20.5f, 4f, 4f, line)
            }
            "icons" -> {
                c.drawRoundRect(4f, 4f, 10f, 10f, 2.2f, 2.2f, line)
                c.drawRoundRect(14f, 4f, 20f, 10f, 2.2f, 2.2f, line)
                c.drawRoundRect(4f, 14f, 10f, 20f, 2.2f, 2.2f, line)
                c.drawRoundRect(14f, 14f, 20f, 20f, 2.2f, 2.2f, line)
            }
            "font" -> {
                solid.textSize = 14f
                solid.typeface = Typeface.DEFAULT_BOLD
                val w = solid.measureText("Aa")
                c.drawText("Aa", 12f - w / 2f, 17.5f, solid)
            }
            "accent" -> {
                c.drawCircle(12f, 12f, 9f, line)
                c.drawCircle(8.5f, 10f, 1.5f, solid)
                c.drawCircle(13f, 7.8f, 1.5f, solid)
                c.drawCircle(16f, 12f, 1.5f, solid)
                c.drawCircle(11.5f, 15.5f, 1.5f, solid)
            }
            "theme" -> {
                c.drawCircle(12f, 12f, 9f, line)
                r.set(3f, 3f, 21f, 21f)
                c.drawArc(r, 90f, 180f, true, solid)
            }
            "haptic" -> {
                c.drawRoundRect(8f, 3.5f, 16f, 20.5f, 2.5f, 2.5f, line)
                c.drawLine(4.5f, 8.5f, 4.5f, 15.5f, line)
                c.drawLine(19.5f, 8.5f, 19.5f, 15.5f, line)
                c.drawLine(2f, 10.5f, 2f, 13.5f, line)
                c.drawLine(22f, 10.5f, 22f, 13.5f, line)
            }
            "bar" -> {
                c.drawRoundRect(3f, 6f, 21f, 18f, 3.5f, 3.5f, line)
                c.drawLine(6.5f, 10f, 9.5f, 10f, line)
                c.drawLine(14f, 10f, 17.5f, 10f, line)
                c.drawLine(6.5f, 14f, 17.5f, 14f, line)
            }
            "play" -> {
                c.drawCircle(12f, 12f, 9f, line)
                val p = Path().apply { moveTo(10f, 8f); lineTo(16f, 12f); lineTo(10f, 16f); close() }
                c.drawPath(p, solid)
            }
        }
        c.restore()
    }
}

/** Soft dim while a list row is pressed. */
@android.annotation.SuppressLint("ClickableViewAccessibility")
internal fun View.pressDim() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().alpha(0.55f).setDuration(60).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().alpha(1f).setDuration(140).start()
        }
        false
    }
}

/**
 * Frosted glass: blurs [source] (the picture behind it) through a RenderNode, adds a dark tint, a top sheen and a rim that
 * fades out downward. Same recipe as the engine's dock glass.
 */
internal class GlassBox(ctx: Context, cornerDp: Int, private val source: View, private val tintAlpha: Int = 118) : LinearLayout(ctx) {
    private val corner = ctx.dp(cornerDp).toFloat()
    private val node = RenderNode("glassbox").apply {
        setRenderEffect(RenderEffect.createBlurEffect(42f, 42f, Shader.TileMode.CLAMP))
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    init {
        setWillNotDraw(false)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                o.setRoundRect(0, 0, v.width, v.height, corner)
            }
        }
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
        canvas.drawColor(Color.argb(tintAlpha, 14, 16, 24))
        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        sheenPaint.shader = LinearGradient(0f, 0f, 0f, minOf(h * 0.55f, 36f * d), Color.argb(40, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, corner, corner, sheenPaint)
        rimPaint.strokeWidth = d
        rimPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(Color.argb(90, 255, 255, 255), Color.argb(14, 255, 255, 255), Color.argb(34, 255, 255, 255)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        rect.set(d / 2, d / 2, w - d / 2, h - d / 2)
        canvas.drawRoundRect(rect, corner - d / 2, corner - d / 2, rimPaint)
    }
}

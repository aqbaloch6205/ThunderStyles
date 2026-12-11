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
import java.util.concurrent.Executors

/** Small decoded copies of the wallpapers for the grid (1080 px / 8 = 135 px wide). */
internal object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    fun get(path: String): Bitmap? = cache.get(path)

    fun load(f: File, cb: (Bitmap) -> Unit) {
        pool.execute {
            val o = BitmapFactory.Options().apply { inSampleSize = 8 }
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
internal class Tile(ctx: Context, private val pal: Pal) : LinearLayout(ctx) {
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
    private val onPick: (Int) -> Unit
) : LinearLayout(ctx) {
    private val items = ArrayList<TextView>()
    var index: Int = 0
        private set

    init {
        orientation = HORIZONTAL
        background = ctx.rounded(pal.chip, 100)
        setPadding(ctx.dp(3), ctx.dp(3), ctx.dp(3), ctx.dp(3))
        labels.forEachIndexed { i, s ->
            val t = TextView(ctx).apply {
                text = s
                textSize = 14f
                gravity = android.view.Gravity.CENTER
                setPadding(ctx.dp(16), ctx.dp(8), ctx.dp(16), ctx.dp(8))
                setOnClickListener { select(i, true) }
            }
            addView(t, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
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

package com.thunder.styles

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Small black pill with a pulsing red dot: "LIVE". */
internal class LiveBadge(ctx: Context) : LinearLayout(ctx) {
    private val dot = View(ctx).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFFFF4D5E.toInt())
        }
    }
    private var pulse: ObjectAnimator? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = ctx.rounded(0xB3000000.toInt(), 100)
        setPadding(ctx.dp(9), ctx.dp(4), ctx.dp(10), ctx.dp(4))
        addView(dot, LayoutParams(ctx.dp(6), ctx.dp(6)).apply { rightMargin = ctx.dp(6) })
        addView(TextView(ctx).apply {
            text = "LIVE"
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(Color.WHITE)
        })
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        pulse = ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, 0.25f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    override fun onDetachedFromWindow() {
        pulse?.cancel()
        super.onDetachedFromWindow()
    }
}

/**
 * One live wallpaper on the Live page: a wide full-bleed card (not a poster row like the still wallpapers),
 * LIVE badge on top, name + one line below, a round play button on the right.
 */
internal class LiveCard(ctx: Context, private val pal: Pal) : FrameLayout(ctx) {
    private val img = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val title = TextView(ctx)
    private val sub = TextView(ctx)

    init {
        val r = ctx.dp(28).toFloat()
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                o.setRoundRect(0, 0, v.width, v.height, r)
            }
        }
        addView(img, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(View(ctx).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, 0xCC05060C.toInt()))
        }, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(130), Gravity.BOTTOM))
        addView(LiveBadge(ctx), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            setMargins(ctx.dp(16), ctx.dp(16), 0, 0)
        })

        val text = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        title.apply {
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 1
        }
        sub.apply {
            textSize = 12.5f
            setTextColor(0xCCFFFFFF.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, ctx.dp(2), 0, 0)
        }
        text.addView(title)
        text.addView(sub)
        addView(text, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            setMargins(ctx.dp(18), 0, ctx.dp(80), ctx.dp(16))
        })

        val play = FrameLayout(ctx).apply { background = ctx.rounded(0x4DFFFFFF, 100) }
        play.addView(Glyph(ctx, "play", Color.WHITE), LayoutParams(ctx.dp(30), ctx.dp(30), Gravity.CENTER))
        addView(play, LayoutParams(ctx.dp(48), ctx.dp(48), Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, ctx.dp(16), ctx.dp(16))
        })
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(context.dp(220), MeasureSpec.EXACTLY)
        )
    }

    fun bind(w: LiveWall) {
        title.text = w.title
        sub.text = listOfNotNull(w.author, w.desc).joinToString("  ·  ").ifEmpty { "Live wallpaper" }
        val d = w.thumb(context.packageManager)
        if (d != null) img.setImageDrawable(d) else img.setImageDrawable(ColorDrawable(pal.chip))
    }
}

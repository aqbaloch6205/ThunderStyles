package com.thunder.styles

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

private fun nameLabel(ctx: Context, pal: Pal, text: String): TextView = TextView(ctx).apply {
    this.text = text
    textSize = 13f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(pal.text)
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
    setPadding(ctx.dp(2), ctx.dp(8), 0, 0)
}

/** Poster-shaped (1080:2460) frame for tiles that are not a picture. */
private class PosterBox(ctx: Context) : FrameLayout(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((w * 2460f / 1080f).toInt(), MeasureSpec.EXACTLY)
        )
    }
}

/** First card of "Recent": tap it to pick a photo from the gallery. */
internal class GalleryTile(ctx: Context, pal: Pal) : LinearLayout(ctx) {
    init {
        orientation = VERTICAL
        val box = PosterBox(ctx).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(blend(pal.chip, pal.accent, 0.10f), blend(pal.chip, pal.accent, 0.30f))
            ).apply { cornerRadius = ctx.dp(16).toFloat() }
        }
        val inner = LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
        }
        // round accent badge with the photo icon
        val badge = FrameLayout(ctx).apply { background = ctx.rounded(pal.accent, 100) }
        badge.addView(Glyph(ctx, "image", Color.WHITE), FrameLayout.LayoutParams(ctx.dp(26), ctx.dp(26), Gravity.CENTER))
        inner.addView(badge, LayoutParams(ctx.dp(54), ctx.dp(54)))
        inner.addView(TextView(ctx).apply {
            text = "Pick a photo"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(pal.text)
            setPadding(ctx.dp(6), ctx.dp(12), ctx.dp(6), 0)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        inner.addView(TextView(ctx).apply {
            text = "from your gallery"
            textSize = 10.5f
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(pal.sub)
            setPadding(ctx.dp(6), ctx.dp(2), ctx.dp(6), 0)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        box.addView(inner, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        addView(box, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(nameLabel(ctx, pal, "Gallery"))
    }
}

/** A live wallpaper in a row: its thumbnail with a small LIVE badge. */
internal class LiveTile(ctx: Context, private val pal: Pal) : LinearLayout(ctx) {
    private val poster = Poster(ctx)
    private val title = nameLabel(ctx, pal, "")

    init {
        orientation = VERTICAL
        val box = FrameLayout(ctx)
        box.addView(poster, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        box.addView(LiveBadge(ctx), FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            setMargins(ctx.dp(8), ctx.dp(8), 0, 0)
        })
        addView(box, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(title)
    }

    fun bind(w: LiveWall) {
        title.text = w.title
        val d = w.thumb(context.packageManager)
        if (d != null) poster.setImageDrawable(d) else poster.setImageDrawable(ColorDrawable(pal.chip))
    }
}

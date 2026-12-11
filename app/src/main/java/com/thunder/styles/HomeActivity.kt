package com.thunder.styles

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class HomeActivity : Activity() {
    private lateinit var pal: Pal

    private class Item(val title: String, val sub: String, val kind: String, val color: Int)
    private class Group(val title: String, val items: List<Item>)

    private val groups = listOf(
        Group("Display", listOf(
            Item("Lock screen", "Clock, shortcuts and notifications", "lock", 0xFF5B7CFF.toInt()),
            Item("Always-on display", "Styles, clocks and schedule", "sun", 0xFFFF9F43.toInt()),
            Item("Clock", "Home and lock clock styles", "clock", 0xFF2EC4A0.toInt()),
            Item("Fingerprint", "Unlock animations and icon styles", "finger", 0xFF3A9BFF.toInt())
        )),
        Group("Sound and feel", listOf(
            Item("Notification sounds", "Tones for messages and alerts", "bell", 0xFFFF6B8A.toInt()),
            Item("Ringtones", "Call tones and per-contact sounds", "music", 0xFF8E63FF.toInt()),
            Item("Haptics", "Vibration feel and strength", "haptic", 0xFF34C38F.toInt())
        )),
        Group("Look", listOf(
            Item("Themes", "Complete looks in one tap", "theme", 0xFF5C6BC0.toInt()),
            Item("Icons", "Shape, size and badges", "icons", 0xFF4F8DFF.toInt()),
            Item("Glass", "Blur, refraction and rim", "glass", 0xFF2FB6E8.toInt()),
            Item("Fonts", "System font and weight", "font", 0xFFFF8A4C.toInt()),
            Item("Accent colour", "System and widget tints", "accent", 0xFFE5589A.toInt()),
            Item("Animations", "App open, close and transitions", "play", 0xFFF5A524.toInt())
        ))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val night = isNight(this)
        pal = Pal(night)
        val designs = WallRepo.load()

        val root = FrameLayout(this).apply { setBackgroundColor(pal.bg) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(28))
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(col)
        }
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            scroll.setPadding(0, b.top, 0, b.bottom)
            WindowInsets.CONSUMED
        }

        col.addView(TextView(this).apply {
            text = "Styles"
            textSize = 34f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(8), dp(28), 0, 0)
        })
        col.addView(TextView(this).apply {
            text = "Make Thunder OS yours"
            textSize = 14f
            setTextColor(pal.sub)
            setPadding(dp(8), dp(2), 0, dp(18))
        })

        col.addView(hero(designs, night), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(172)
        ))

        for (g in groups) {
            col.addView(TextView(this).apply {
                text = g.title
                textSize = 13f
                setTextColor(pal.sub)
                setPadding(dp(10), dp(24), 0, dp(8))
            })
            col.addView(group(g))
        }

        col.addView(TextView(this).apply {
            text = "Thunder OS  ·  Powered by QcloudFx"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(pal.sub)
            setPadding(0, dp(26), 0, 0)
        })

        setContentView(root)
        barsFor(night)
    }

    private fun openWallpapers() {
        startActivity(Intent(this, WallpapersActivity::class.java))
    }

    private fun hero(designs: List<Design>, night: Boolean): View {
        val card = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(blend(pal.card, pal.accent, if (night) 0.16f else 0.10f), pal.card)
            ).apply { cornerRadius = dp(28).toFloat() }
            clipToOutline = true
            setOnClickListener { openWallpapers() }
            pressScale()
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(16), dp(8), dp(16))
        }
        left.addView(TextView(this).apply {
            text = "Wallpapers"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
        })
        left.addView(TextView(this).apply {
            text = "${designs.size} designs, light and dark"
            textSize = 13f
            setTextColor(pal.sub)
            setPadding(0, dp(2), 0, dp(14))
        })
        left.addView(TextView(this).apply {
            text = "Browse"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = rounded(pal.accent, 100)
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(left, FrameLayout.LayoutParams((resources.displayMetrics.widthPixels * 0.40f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START))

        // three posters, one per first categories, calm and straight
        val picks = designs.groupBy { it.category }.values.map { it.first() }.take(3)
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(18), 0)
        }
        picks.forEachIndexed { i, d ->
            val p = Poster(this).apply { translationY = if (i == 1) -dp(6).toFloat() else dp(6).toFloat() }
            loadThumb(p, d.file(night), pal.chip)
            strip.addView(p, LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) leftMargin = dp(8)
            })
        }
        card.addView(strip, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END
        ))
        return card
    }

    /** ColorOS-style grouped list: one rounded surface, rows split by hairlines. */
    private fun group(g: Group): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(pal.card, 24)
            clipToOutline = true
        }
        g.items.forEachIndexed { i, item ->
            box.addView(row(item))
            if (i < g.items.size - 1) {
                box.addView(View(this).apply { setBackgroundColor(blend(pal.card, pal.sub, 0.16f)) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { leftMargin = dp(70) })
            }
        }
        return box
    }

    private fun row(item: Item): View {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            setOnClickListener {
                Toast.makeText(this@HomeActivity, "${item.title}: coming soon", Toast.LENGTH_SHORT).show()
            }
            pressDim()
        }
        val badge = FrameLayout(this).apply {
            background = rounded(item.color, 13)
        }
        badge.addView(Glyph(this, item.kind), FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        r.addView(badge, LinearLayout.LayoutParams(dp(40), dp(40)))

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
        }
        texts.addView(TextView(this).apply {
            text = item.title
            textSize = 16f
            setTextColor(pal.text)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        texts.addView(TextView(this).apply {
            text = item.sub
            textSize = 12f
            setTextColor(pal.sub)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1), 0, 0)
        })
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(TextView(this).apply {
            text = "Soon"
            textSize = 12f
            setTextColor(pal.sub)
            background = rounded(pal.chip, 100)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        })
        return r
    }
}

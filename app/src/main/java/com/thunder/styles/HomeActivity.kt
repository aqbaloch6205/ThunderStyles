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

    private class Item(val title: String, val sub: String, val kind: String, val c1: Int, val c2: Int, val target: Class<*>? = null, val action: String? = null, val pkg: String = "com.thunder.lockstyles", val missing: String = "Thunder Lock Styles is not installed")

    private val items = listOf(
        Item("Lock screen", "Clock, shortcuts and notifications", "lock", 0xFF6C7BFF.toInt(), 0xFF9B6BFF.toInt(), action = "com.thunder.lockstyles.action.SCREENS"),
        Item("Always-on display", "Styles, clocks and schedule", "sun", 0xFFFFA24C.toInt(), 0xFFFF6B6B.toInt()),
        Item("Unlock style", "Lock screen effect and home settle", "finger", 0xFF2EC4B6.toInt(), 0xFF3A86FF.toInt(), UnlockActivity::class.java),
        Item("Weather", "City, service and updates", "sun", 0xFF38BDF8.toInt(), 0xFF3A86FF.toInt(), WeatherSettingsActivity::class.java),
        Item("Notification sounds", "Tones for messages and alerts", "bell", 0xFFFF6B9A.toInt(), 0xFFFF8E5E.toInt()),
        Item("Ringtones", "Call tones and per-contact sounds", "music", 0xFF8E63FF.toInt(), 0xFF5B7CFF.toInt()),
        Item("Clock", "Home and lock clock styles", "clock", 0xFF3DDC97.toInt(), 0xFF2EC4B6.toInt()),
        Item("Icons", "Shape, size and badges", "icons", 0xFF5B7CFF.toInt(), 0xFF38BDF8.toInt()),
        Item("Glass", "Blur, refraction and rim", "glass", 0xFF38BDF8.toInt(), 0xFF8E63FF.toInt()),
        Item("Fonts", "System font and weight", "font", 0xFFFF8E5E.toInt(), 0xFFFFC85E.toInt()),
        Item("Accent colour", "System and widget tints", "accent", 0xFFFF5E8A.toInt(), 0xFF8E63FF.toInt()),
        Item("Themes", "Complete looks in one tap", "theme", 0xFF475569.toInt(), 0xFF6C7BFF.toInt()),
        Item("Haptics", "Vibration feel and strength", "haptic", 0xFF3DDC97.toInt(), 0xFF5B7CFF.toInt()),
        Item("Animations", "App open, close and transitions", "play", 0xFFFFA24C.toInt(), 0xFFFF5E8A.toInt()),
        Item("System UI", "Status bar, notifications and more", "sysui", 0xFF38BDF8.toInt(), 0xFF3A86FF.toInt(),
            action = "com.thunder.systemui.action.OPEN", pkg = "com.thunder.systemui", missing = "Thunder SystemUI is not installed")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val night = isNight(this)
        pal = Pal(night)
        val designs = WallRepo.load()

        // soft colour glow at the back; the cards frost over it
        val root = FrameLayout(this)
        root.addView(Aurora(this, night), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(28))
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
            text = "THUNDER OS"
            textSize = 12f
            letterSpacing = 0.18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.accent)
            setPadding(dp(4), dp(20), 0, 0)
        })
        col.addView(TextView(this).apply {
            text = "Styles"
            textSize = 36f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(4), 0, 0, 0)
        })
        col.addView(TextView(this).apply {
            text = "Make your phone yours"
            textSize = 14f
            setTextColor(pal.sub)
            setPadding(dp(4), dp(2), 0, dp(18))
        })

        col.addView(hero(designs, night), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(184)
        ))

        col.addView(TextView(this).apply {
            text = "Personalise"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.sub)
            setPadding(dp(4), dp(24), 0, dp(10))
        })

        var i = 0
        while (i < items.size) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(card(items[i], night), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = dp(6)
            })
            if (i + 1 < items.size) {
                row.addView(card(items[i + 1], night), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    leftMargin = dp(6)
                })
            }
            col.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) })
            i += 2
        }

        col.addView(TextView(this).apply {
            text = "Thunder OS  ·  Powered by QcloudFx"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(pal.sub)
            setPadding(0, dp(14), 0, 0)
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
                GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF4F6BFF.toInt(), 0xFF8E63FF.toInt())
            ).apply { cornerRadius = dp(30).toFloat() }
            clipToOutline = true
            setOnClickListener { openWallpapers() }
            pressScale()
        }

        // three posters, fanned, cropped by the card; kept clear of the text on the left
        val picks = designs.groupBy { it.category }.values.map { it.first() }.take(3)
        val specs = listOf(Triple(-7f, 108, 28), Triple(2f, 56, 14), Triple(8f, -4, 36))
        for (k in listOf(0, 2, 1)) {
            if (k >= picks.size) continue
            val (rot, endM, topM) = specs[k]
            val p = Poster(this).apply {
                rotation = rot
                elevation = dp(6).toFloat()
            }
            loadThumb(p, picks[k].file(night), 0x33FFFFFF)
            card.addView(p, FrameLayout.LayoutParams(dp(74), dp(169), Gravity.END or Gravity.TOP).apply {
                rightMargin = dp(endM)
                topMargin = dp(topM)
            })
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(18), dp(4), dp(18))
        }
        left.addView(TextView(this).apply {
            text = "Wallpapers"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 1
        })
        left.addView(TextView(this).apply {
            text = "${designs.size} designs\nLight and dark"
            textSize = 13f
            setTextColor(0xCCFFFFFF.toInt())
            setPadding(0, dp(3), 0, dp(16))
        })
        left.addView(TextView(this).apply {
            text = "Browse"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF3F55E8.toInt())
            background = rounded(Color.WHITE, 100)
            setPadding(dp(20), dp(9), dp(20), dp(9))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(left, FrameLayout.LayoutParams((resources.displayMetrics.widthPixels * 0.44f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START))
        return card
    }

    private fun card(item: Item, night: Boolean): View {
        val bg = FrostDrawable(this, night, 28, item.c1, if (night) 0.22f else 0.14f)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            minimumHeight = dp(150)
            setPadding(dp(18), dp(18), dp(18), dp(16))
            setOnClickListener {
                if (item.action != null) try {
                    // the Lock screen page lives in Thunder Lock Styles (Screens), the System UI page (Status bar, notifications ...) in Thunder SystemUI
                    startActivity(Intent(item.action).setPackage(item.pkg))
                } catch (e: android.content.ActivityNotFoundException) {
                    Toast.makeText(this@HomeActivity, item.missing, Toast.LENGTH_LONG).show()
                }
                else if (item.target != null) try {
                    startActivity(Intent(this@HomeActivity, item.target))
                } catch (e: android.content.ActivityNotFoundException) {
                    // package manager still has the old manifest (APK replaced without a reboot)
                    Toast.makeText(this@HomeActivity, "Reboot once to finish the update", Toast.LENGTH_LONG).show()
                }
                else Toast.makeText(this@HomeActivity, "${item.title}: coming soon", Toast.LENGTH_SHORT).show()
            }
            pressScale()
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val badge = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(item.c1, item.c2))
                .apply { cornerRadius = dp(16).toFloat() }
        }
        badge.addView(Glyph(this, item.kind), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        top.addView(badge, LinearLayout.LayoutParams(dp(46), dp(46)))
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        if (item.target == null && item.action == null) top.addView(TextView(this).apply {
            text = "Soon"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.sub)
            background = rounded(if (night) 0x26FFFFFF else 0x14000000, 100)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(top)
        box.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        box.addView(TextView(this).apply {
            text = item.title
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(12), 0, 0)
        })
        // always two lines high, so the titles of neighbouring cards line up
        box.addView(TextView(this).apply {
            text = item.sub
            textSize = 12f
            setTextColor(pal.sub)
            minLines = 2
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        })
        return box
    }
}

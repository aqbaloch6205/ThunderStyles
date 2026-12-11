package com.thunder.styles

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class PreviewActivity : Activity() {
    private lateinit var design: Design
    private var night = false
    private var busy = false
    private var panelShown = true
    private var shownPath: String? = null
    private lateinit var image: ImageView
    private lateinit var panel: LinearLayout
    private lateinit var back: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val id = intent.getStringExtra("id")
        val d = WallRepo.load().firstOrNull { it.id == id }
        if (d == null) {
            finish()
            return
        }
        design = d
        night = intent.getBooleanExtra("night", isNight(this))
        barsFor(true)

        val dark = Pal(true)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setOnClickListener { togglePanel() }
        }
        root.addView(image, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        back = GlassBox(this, 22, image, 96).apply {
            gravity = Gravity.CENTER
            setOnClickListener { finish() }
            addView(Glyph(this@PreviewActivity, "back"), LinearLayout.LayoutParams(dp(24), dp(24)))
        }
        root.addView(back, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.START).apply {
            setMargins(dp(14), dp(10), 0, 0)
        })

        // ---- bottom panel ----
        panel = GlassBox(this, 32, image, 118).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            isClickable = true
        }
        panel.addView(TextView(this).apply {
            text = design.title
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        panel.addView(TextView(this).apply {
            text = design.categoryTitle
            textSize = 13f
            setTextColor(0xB3FFFFFF.toInt())
            setPadding(0, 0, 0, dp(12))
        })

        val seg = Segment(this, listOf("Light", "Dark"), dark, true, 0x2EFFFFFF) { i ->
            night = i == 1
            showVariant()
        }
        seg.select(if (night) 1 else 0, false)
        panel.addView(seg, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun button(label: String, filled: Boolean, which: Int, last: Boolean) {
            val b = TextView(this).apply {
                text = label
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = rounded(if (filled) dark.accent else 0x33FFFFFF, 100)
                setPadding(dp(8), dp(12), dp(8), dp(12))
                setOnClickListener { setWallpaper(which) }
            }
            buttons.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (!last) rightMargin = dp(8)
            })
        }
        button("Home", false, Applier.HOME, false)
        button("Lock", false, Applier.LOCK, false)
        button("Both", true, Applier.BOTH, true)
        panel.addView(buttons)

        val p = Prefs.of(this)
        panel.addView(View(this).apply { setBackgroundColor(0x1FFFFFFF) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(14); bottomMargin = dp(12)
            })
        val autoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val autoText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        autoText.addView(TextView(this).apply {
            text = "Auto light / dark"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        autoText.addView(TextView(this).apply {
            text = "Light picture by day, Dark picture in dark theme"
            textSize = 12f
            setTextColor(0x99FFFFFF.toInt())
            setPadding(0, dp(2), 0, 0)
        })
        autoRow.addView(autoText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        autoRow.addView(Switch(this).apply {
            isChecked = p.getBoolean("auto_on", false) && p.getString("auto_id", null) == design.id
            setOnCheckedChangeListener { _, on -> setAuto(on) }
        })
        panel.addView(autoRow)

        root.addView(panel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
        ).apply { setMargins(dp(14), 0, dp(14), dp(14)) })

        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            (panel.layoutParams as FrameLayout.LayoutParams).bottomMargin = b.bottom + dp(14)
            (back.layoutParams as FrameLayout.LayoutParams).topMargin = b.top + dp(10)
            panel.requestLayout()
            back.requestLayout()
            WindowInsets.CONSUMED
        }

        setContentView(root)
        showVariant()
    }

    private fun showVariant() {
        val f = design.file(night) ?: return
        val path = f.path
        shownPath = path
        Thumbs.get(path)?.let { image.setImageBitmap(it); refreshGlass() }   // stand-in until the full picture is decoded
        Thread {
            val bmp = try { BitmapFactory.decodeFile(path) } catch (t: Throwable) { null }
            runOnUiThread {
                if (!isDestroyed && shownPath == path && bmp != null) { image.setImageBitmap(bmp); refreshGlass() }
            }
        }.start()
    }

    private fun refreshGlass() {
        panel.invalidate()
        back.invalidate()
    }

    private fun togglePanel() {
        panelShown = !panelShown
        if (panelShown) {
            panel.visibility = View.VISIBLE
            panel.animate().alpha(1f).translationY(0f).setDuration(200).start()
        } else {
            panel.animate().alpha(0f).translationY(dp(40).toFloat()).setDuration(200)
                .withEndAction { if (!panelShown) panel.visibility = View.INVISIBLE }
                .start()
        }
    }

    private fun setWallpaper(which: Int) {
        val f = design.file(night) ?: return
        if (busy) return
        busy = true
        Toast.makeText(this, "Applying…", Toast.LENGTH_SHORT).show()
        val app = applicationContext
        Thread {
            val ok = Applier.apply(app, f, which)
            runOnUiThread {
                busy = false
                Toast.makeText(this, if (ok) "Wallpaper set" else "Could not set wallpaper", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private fun setAuto(on: Boolean) {
        val p = Prefs.of(this)
        if (!on) {
            p.edit().putBoolean("auto_on", false).apply()
            return
        }
        p.edit().putBoolean("auto_on", true).putString("auto_id", design.id).remove("auto_last").apply()
        val n = isNight(this)
        val f = design.file(n) ?: return
        val app = applicationContext
        Thread {
            if (Applier.apply(app, f, Applier.BOTH)) p.edit().putBoolean("auto_last", n).apply()
            runOnUiThread { Toast.makeText(this, "Auto light / dark on", Toast.LENGTH_SHORT).show() }
        }.start()
    }
}

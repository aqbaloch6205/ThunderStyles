package com.thunder.styles

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class WallpapersActivity : Activity() {
    private var variantNight = false
    private lateinit var pal: Pal
    private val bound = ArrayList<Pair<Tile, Design>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val uiNight = isNight(this)
        variantNight = uiNight
        pal = Pal(uiNight)
        val designs = WallRepo.load()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pal.bg)
        }
        root.setOnApplyWindowInsetsListener { v, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, b.top, 0, b.bottom)
            WindowInsets.CONSUMED
        }

        // ---- top bar: back, title, Light / Dark ----
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(6))
        }
        bar.addView(android.widget.FrameLayout(this).apply {
            background = rounded(pal.chip, 100)
            setOnClickListener { finish() }
            pressScale()
            addView(Glyph(this@WallpapersActivity, "back", pal.text),
                android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(TextView(this).apply {
            text = "Wallpapers"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val variant = Segment(this, listOf("Light", "Dark"), pal, false) { i ->
            variantNight = i == 1
            bound.forEach { (t, d) -> t.bind(d, variantNight) }
        }
        variant.select(if (variantNight) 1 else 0, false)
        bar.addView(variant)
        root.addView(bar)

        if (designs.isEmpty()) {
            root.addView(TextView(this).apply {
                text = "No wallpapers found.\n\nThe ROM keeps them in:\n${WallRepo.ROM_ROOT}\n\n" +
                    "Quick test without flashing (adb push the folder):\n${WallRepo.DEV_ROOT}"
                textSize = 14f
                setTextColor(pal.sub)
                setPadding(dp(24), dp(32), dp(24), dp(24))
            })
            setContentView(root)
            barsFor(uiNight)
            return
        }

        // ---- one section per category, posters scroll sideways ----
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(28))
        }
        for ((cat, list) in designs.groupBy { it.category }) {
            val head = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
                setPadding(dp(20), dp(22), dp(20), dp(12))
            }
            head.addView(TextView(this).apply {
                text = cat.replace('_', ' ')
                textSize = 19f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(pal.text)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            head.addView(TextView(this).apply {
                text = if (list.size == 1) "1 design" else "${list.size} designs"
                textSize = 12f
                setTextColor(pal.sub)
            })
            col.addView(head)

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), 0, dp(8), 0)
            }
            for (d in list) {
                val t = Tile(this, pal, false)
                t.bind(d, variantNight)
                t.setOnClickListener { openPreview(d) }
                t.pressScale()
                bound.add(t to d)
                row.addView(t, LinearLayout.LayoutParams(dp(116), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = dp(12)
                })
            }
            col.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                addView(row)
            })
        }
        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(col)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        barsFor(uiNight)
    }

    private fun openPreview(d: Design) {
        startActivity(
            Intent(this, PreviewActivity::class.java)
                .putExtra("id", d.id)
                .putExtra("night", variantNight)
        )
    }
}

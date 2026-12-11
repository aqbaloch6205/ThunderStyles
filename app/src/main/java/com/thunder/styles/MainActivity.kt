package com.thunder.styles

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.drawable.ColorDrawable

class MainActivity : Activity() {
    private var designs: List<Design> = emptyList()
    private var shown: List<Design> = emptyList()
    private var category: String? = null
    private var variantNight = false
    private lateinit var pal: Pal
    private lateinit var tiles: TileAdapter
    private lateinit var count: TextView
    private lateinit var chips: LinearLayout
    private lateinit var grid: GridView
    private lateinit var empty: TextView
    private lateinit var wallpapersPane: LinearLayout
    private lateinit var stylesPane: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val uiNight = isNight(this)
        variantNight = uiNight
        pal = Pal(uiNight)
        designs = WallRepo.load()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pal.bg)
        }
        root.setOnApplyWindowInsetsListener { v, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, b.top, 0, b.bottom)
            WindowInsets.CONSUMED
        }

        // ---- header ----
        root.addView(TextView(this).apply {
            text = "Wallpapers & Styles"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(20), dp(18), dp(20), dp(2))
        })
        root.addView(TextView(this).apply {
            text = "Thunder OS  ·  Powered by QcloudFx"
            textSize = 13f
            setTextColor(pal.sub)
            setPadding(dp(20), 0, dp(20), 0)
        })

        val tabs = Segment(this, listOf("Wallpapers", "Styles"), pal) { i ->
            wallpapersPane.visibility = if (i == 0) View.VISIBLE else View.GONE
            stylesPane.visibility = if (i == 1) View.VISIBLE else View.GONE
        }
        root.addView(tabs, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(20), dp(14), dp(20), dp(4)) })

        // ---- wallpapers pane ----
        wallpapersPane = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), dp(8), dp(16), dp(4))
            addView(chips)
        }
        wallpapersPane.addView(chipScroll)

        count = TextView(this).apply {
            textSize = 13f
            setTextColor(pal.sub)
        }
        val variant = Segment(this, listOf("Light", "Dark"), pal) { i ->
            variantNight = i == 1
            tiles.notifyDataSetChanged()
        }
        variant.select(if (variantNight) 1 else 0, false)
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(2))
            addView(count, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(variant)
        }
        wallpapersPane.addView(info)

        tiles = TileAdapter()
        grid = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = dp(10)
            verticalSpacing = dp(16)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            clipToPadding = false
            setPadding(dp(16), dp(10), dp(16), dp(24))
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            setAdapter(tiles)
            setOnItemClickListener { _, _, pos, _ -> openPreview(shown[pos]) }
        }
        wallpapersPane.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        empty = TextView(this).apply {
            text = "No wallpapers found.\n\nThe ROM keeps them in:\n${WallRepo.ROM_ROOT}\n\n" +
                "Quick test without flashing (adb push the folder):\n${WallRepo.DEV_ROOT}"
            textSize = 14f
            setTextColor(pal.sub)
            setPadding(dp(24), dp(32), dp(24), dp(24))
            visibility = View.GONE
        }
        wallpapersPane.addView(empty)
        root.addView(wallpapersPane, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---- styles pane (next steps) ----
        stylesPane = buildStylesPane()
        stylesPane.visibility = View.GONE
        root.addView(stylesPane, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        buildChips()
        refresh()
    }

    private fun buildChips() {
        chips.removeAllViews()
        val cats = listOf<String?>(null) + designs.map { it.category }.distinct()
        for (c in cats) {
            val sel = c == category
            val chip = TextView(this).apply {
                text = c?.replace('_', ' ') ?: "All"
                textSize = 14f
                setTextColor(if (sel) Color.WHITE else pal.text)
                background = rounded(if (sel) pal.accent else pal.chip, 100)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener {
                    category = c
                    buildChips()
                    refresh()
                }
            }
            chips.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(8) })
        }
    }

    private fun refresh() {
        shown = designs.filter { category == null || it.category == category }
        count.text = "${shown.size} designs  ·  light + dark"
        val none = designs.isEmpty()
        grid.visibility = if (none) View.GONE else View.VISIBLE
        empty.visibility = if (none) View.VISIBLE else View.GONE
        tiles.notifyDataSetChanged()
        grid.setSelection(0)
    }

    private fun openPreview(d: Design) {
        startActivity(
            Intent(this, PreviewActivity::class.java)
                .putExtra("id", d.id)
                .putExtra("night", variantNight)
        )
    }

    private fun buildStylesPane(): ScrollView {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        col.addView(TextView(this).apply {
            text = "More customization will live here, step by step."
            textSize = 13f
            setTextColor(pal.sub)
            setPadding(dp(4), 0, dp(4), dp(10))
        })
        val rows = listOf(
            "Glass" to "Blur, refraction and rim of the dock, popups and cards",
            "Icons" to "Icon shape, size and badges",
            "Clock" to "Lock screen and home clock styles",
            "Accent colour" to "System accent and widget tints",
            "Fonts" to "System font and weight"
        )
        for ((t, d) in rows) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                background = rounded(pal.card, 20)
                setPadding(dp(18), dp(16), dp(18), dp(16))
                alpha = 0.6f
            }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(this).apply {
                text = t
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(pal.text)
            })
            texts.addView(TextView(this).apply {
                text = d
                textSize = 12f
                setTextColor(pal.sub)
            })
            card.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(TextView(this).apply {
                text = "Soon"
                textSize = 12f
                setTextColor(pal.sub)
                background = rounded(pal.chip, 100)
                setPadding(dp(12), dp(5), dp(12), dp(5))
            })
            col.addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }
        return ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(col)
        }
    }

    private inner class TileAdapter : BaseAdapter() {
        override fun getCount(): Int = shown.size
        override fun getItem(position: Int): Any = shown[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val t = (convertView as? Tile) ?: Tile(this@MainActivity, pal)
            t.bind(shown[position], variantNight)
            return t
        }
    }
}

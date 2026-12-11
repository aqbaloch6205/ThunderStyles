package com.thunder.styles

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

class WallpapersActivity : Activity() {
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

        // ---- top bar ----
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(20), dp(4))
        }
        bar.addView(TextView(this).apply {
            text = "‹"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(pal.text)
            background = rounded(pal.chip, 100)
            setOnClickListener { finish() }
            pressScale()
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(TextView(this).apply {
            text = "Wallpapers"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(14), 0, 0, 0)
        })
        root.addView(bar)

        // ---- category chips ----
        chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), dp(10), dp(16), dp(4))
            addView(chips)
        })

        // ---- count + Light / Dark ----
        count = TextView(this).apply {
            textSize = 13f
            setTextColor(pal.sub)
        }
        val variant = Segment(this, listOf("Light", "Dark"), pal, false) { i ->
            variantNight = i == 1
            tiles.notifyDataSetChanged()
        }
        variant.select(if (variantNight) 1 else 0, false)
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(2))
            addView(count, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(variant)
        })

        // ---- grid ----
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
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        empty = TextView(this).apply {
            text = "No wallpapers found.\n\nThe ROM keeps them in:\n${WallRepo.ROM_ROOT}\n\n" +
                "Quick test without flashing (adb push the folder):\n${WallRepo.DEV_ROOT}"
            textSize = 14f
            setTextColor(pal.sub)
            setPadding(dp(24), dp(32), dp(24), dp(24))
            visibility = View.GONE
        }
        root.addView(empty)

        setContentView(root)
        barsFor(uiNight)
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
                setSingleLine()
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

    private inner class TileAdapter : BaseAdapter() {
        override fun getCount(): Int = shown.size
        override fun getItem(position: Int): Any = shown[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val t = (convertView as? Tile) ?: Tile(this@WallpapersActivity, pal)
            t.bind(shown[position], variantNight)
            return t
        }
    }
}

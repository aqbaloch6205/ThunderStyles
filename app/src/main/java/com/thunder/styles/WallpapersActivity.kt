package com.thunder.styles

import android.app.Activity
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.MediaStore
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class WallpapersActivity : Activity() {
    private var variantNight = false
    private var uiNight = false
    private var liveMode = false
    private lateinit var pal: Pal
    private var designs: List<Design> = emptyList()
    private var lives: List<LiveWall> = emptyList()
    private val bound = ArrayList<Pair<Tile, Design>>()
    private val recentBound = ArrayList<Pair<Tile, Design>>()

    private lateinit var titleView: TextView
    private lateinit var variant: Segment
    private lateinit var normalScroll: ScrollView
    private lateinit var liveScroll: ScrollView
    private lateinit var current: View
    private lateinit var recentSec: Section
    private lateinit var liveSec: Section
    private lateinit var liveEmpty: TextView

    private class Section(val card: LinearLayout, val chip: TextView, val row: LinearLayout, val scroll: HorizontalScrollView)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_page_in, R.anim.oem_page_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_page_back_in, R.anim.oem_page_out)

        uiNight = isNight(this)
        variantNight = uiNight
        pal = Pal(uiNight)
        designs = WallRepo.load()

        val root = FrameLayout(this)
        root.addView(Aurora(this, uiNight), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // ---- top bar: frosted back button, title, Light / Dark ----
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }
        bar.addView(FrameLayout(this).apply {
            background = FrostDrawable(this@WallpapersActivity, uiNight, 22)
            setOnClickListener { finish() }
            pressScale()
            addView(Glyph(this@WallpapersActivity, "back", pal.text), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        titleView = TextView(this).apply {
            text = "Wallpapers"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(14), 0, 0, 0)
            maxLines = 1
        }
        bar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        variant = Segment(this, listOf("Light", "Dark"), pal, false) { i ->
            variantNight = i == 1
            bound.forEach { (t, d) -> t.bind(d, variantNight, fade = true) }
            recentBound.forEach { (t, d) -> t.bind(d, variantNight, fade = true) }
        }
        variant.applyColors(if (uiNight) 0x2EFFFFFF else 0x14000000, pal.text)
        variant.select(if (variantNight) 1 else 0, false)
        bar.addView(variant)
        content.addView(bar)

        // ---- normal page: Recent (Gallery card + last 5), then one frosted section per category ----
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(112))   // room for the floating switch
        }
        val sections = ArrayList<View>()
        recentSec = section("Recent", "Last ${Recents.MAX}")
        col.addView(recentSec.card, cardLp())
        sections.add(recentSec.card)

        if (designs.isEmpty()) {
            col.addView(TextView(this).apply {
                text = "No wallpapers found.\n\nThe ROM keeps them in:\n${WallRepo.ROM_ROOT}\n\n" +
                    "Quick test without flashing (adb push the folder):\n${WallRepo.DEV_ROOT}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(pal.sub)
                setPadding(dp(8), dp(16), dp(8), dp(8))
            })
        } else {
            for ((cat, list) in designs.groupBy { it.category }) {
                val s = section(cat.replace('_', ' '), if (list.size == 1) "1 design" else "${list.size} designs")
                for (d in list) {
                    val t = Tile(this, pal, false)
                    t.bind(d, variantNight)
                    t.setOnClickListener { openPreview(d) }
                    t.pressScale()
                    bound.add(t to d)
                    addToRow(s.row, t)
                }
                col.addView(s.card, cardLp())
                sections.add(s.card)
            }
        }
        normalScroll = scroller(col)

        // ---- live page ----
        liveSec = section("Live wallpapers", "0 live")
        liveEmpty = TextView(this).apply {
            text = "No live wallpapers installed.\n\nA live wallpaper is a normal APK whose package starts with " +
                "${LiveRepo.PREFIX}\n\nROM: ${LiveRepo.ROM_DIR}<Name>/<Name>.apk\nTest: adb install -r <Name>.apk\n\n" +
                "It shows up here by itself."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(pal.sub)
            setPadding(dp(20), 0, dp(20), dp(20))
            visibility = View.GONE
        }
        liveSec.card.addView(liveEmpty)
        val liveCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(112))
        }
        liveCol.addView(liveSec.card, cardLp())
        liveScroll = scroller(liveCol)
        liveScroll.visibility = View.GONE
        current = normalScroll

        val pages = FrameLayout(this)
        pages.addView(normalScroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        pages.addView(liveScroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.addView(pages, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---- floating switch: Wallpapers / Live ----
        val modeSeg = Segment(this, listOf("Wallpapers", "Live"), pal, false, 0) { i -> showMode(i == 1) }
        modeSeg.applyColors(0, pal.sub)
        val pill = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(pal.card)
                cornerRadius = dp(100).toFloat()
                setStroke(dp(1), if (uiNight) 0x24FFFFFF else 0x10000000)
            }
            elevation = dp(10).toFloat()
            addView(modeSeg, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(pill, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = dp(16) })

        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            content.setPadding(0, b.top, 0, b.bottom)
            (pill.layoutParams as FrameLayout.LayoutParams).bottomMargin = b.bottom + dp(16)
            pill.requestLayout()
            WindowInsets.CONSUMED
        }

        setContentView(root)
        barsFor(uiNight)

        // sections rise in one after another, then the switch
        sections.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = dp(28).toFloat()
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(120L + i * 55L).setDuration(520).setInterpolator(Motion.fluid).start()
        }
        pill.alpha = 0f
        pill.translationY = dp(24).toFloat()
        pill.animate().alpha(1f).translationY(0f).setStartDelay(260).setDuration(480).setInterpolator(Motion.fluid).start()
    }

    override fun onResume() {
        super.onResume()
        // back from the system's live wallpaper preview: was it really set?
        val p = Prefs.of(this)
        val pending = p.getString("live_pending", null)
        if (pending != null) {
            p.edit().remove("live_pending").apply()
            val cur = try { WallpaperManager.getInstance(this).wallpaperInfo?.component?.flattenToString() } catch (t: Throwable) { null }
            if (cur == pending) {
                Recents.add(this, "l", pending)
                // otherwise "Auto light / dark" would replace the live wallpaper
                p.edit().putBoolean("auto_on", false).apply()
            }
        }
        lives = LiveRepo.load(this)
        Recents.prune(this)
        fillRecent()
        fillLive()
    }

    // ------------------------------------------------------------------ pieces

    private fun cardLp() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(14) }

    private fun scroller(col: View) = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
        addView(col)
    }

    private fun addToRow(row: LinearLayout, v: View) {
        row.addView(v, LinearLayout.LayoutParams(dp(112), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(12) })
    }

    /** A frosted card with a title, a count chip and a row of posters that scrolls sideways. */
    private fun section(title: String, chipText: String): Section {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = FrostDrawable(this@WallpapersActivity, uiNight, 28)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat())
                }
            }
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(16), dp(12))
        }
        head.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val chip = TextView(this).apply {
            text = chipText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(pal.sub)
            background = rounded(if (uiNight) 0x24FFFFFF else 0x12000000, 100)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        head.addView(chip)
        card.addView(head)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(14), 0, dp(2), dp(14))
        }
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(row)
        }
        card.addView(scroll)
        return Section(card, chip, row, scroll)
    }

    /** Recent = the Gallery card, then the last wallpapers the user set (ROM designs, gallery photos, live ones). */
    private fun fillRecent() {
        val row = recentSec.row
        row.removeAllViews()
        recentBound.clear()
        val g = GalleryTile(this, pal)
        g.setOnClickListener { pickPhoto() }
        g.pressScale()
        addToRow(row, g)
        for (r in Recents.list(this)) {
            when (r.kind) {
                "d" -> designs.firstOrNull { it.id == r.ref }?.let { d ->
                    val t = Tile(this, pal, false)
                    t.bind(d, variantNight)
                    t.setOnClickListener { openPreview(d) }
                    t.pressScale()
                    recentBound.add(t to d)
                    addToRow(row, t)
                }
                "g" -> Recents.galleryDesign(this, r.ref)?.let { d ->
                    val t = Tile(this, pal, false)
                    t.bind(d, false)
                    t.setOnClickListener { openGallery(r.ref) }
                    t.pressScale()
                    addToRow(row, t)
                }
                "l" -> lives.firstOrNull { it.component.flattenToString() == r.ref }?.let { w ->
                    val t = LiveTile(this, pal)
                    t.bind(w)
                    t.setOnClickListener { openLive(w) }
                    t.pressScale()
                    addToRow(row, t)
                }
            }
        }
    }

    private fun fillLive() {
        val row = liveSec.row
        row.removeAllViews()
        liveSec.chip.text = "${lives.size} live"
        liveEmpty.visibility = if (lives.isEmpty()) View.VISIBLE else View.GONE
        liveSec.scroll.visibility = if (lives.isEmpty()) View.GONE else View.VISIBLE
        for (w in lives) {
            val t = LiveTile(this, pal)
            t.bind(w)
            t.setOnClickListener { openLive(w) }
            t.pressScale()
            addToRow(row, t)
        }
    }

    /** Floating switch: Wallpapers <-> Live. The page cross-fades; Light / Dark only makes sense for Wallpapers. */
    private fun showMode(live: Boolean) {
        if (live == liveMode) return
        liveMode = live
        val inV = if (live) liveScroll else normalScroll
        val outV = if (live) normalScroll else liveScroll
        current = inV
        titleView.text = if (live) "Live wallpapers" else "Wallpapers"
        inV.animate().cancel()
        inV.visibility = View.VISIBLE
        inV.alpha = 0f
        inV.translationY = dp(18).toFloat()
        inV.animate().alpha(1f).translationY(0f).setStartDelay(60).setDuration(380).setInterpolator(Motion.fluid).start()
        outV.animate().cancel()
        outV.animate().alpha(0f).setStartDelay(0).setDuration(140).setInterpolator(Motion.standard)
            .withEndAction { if (current !== outV) outV.visibility = View.GONE }.start()
        variant.animate().cancel()
        if (live) {
            variant.animate().alpha(0f).setStartDelay(0).setDuration(160)
                .withEndAction { if (liveMode) variant.visibility = View.GONE }.start()
        } else {
            variant.visibility = View.VISIBLE
            variant.animate().alpha(1f).setStartDelay(0).setDuration(240).start()
        }
    }

    // ------------------------------------------------------------------ actions

    private fun pickPhoto() {
        try {
            startActivityForResult(Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), REQ_PICK)
        } catch (t: Throwable) {
            try {
                startActivityForResult(
                    Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), REQ_PICK
                )
            } catch (t2: Throwable) {
                Log2.e("no photo picker", t2)
                Toast.makeText(this, "No photo picker found", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQ_PICK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val app = applicationContext
        // copy the photo first, then open it in the same preview the ROM wallpapers use
        Thread {
            val f = GalleryPick.import(app, uri)
            runOnUiThread {
                if (f == null) {
                    Toast.makeText(app, "Could not open that photo", Toast.LENGTH_SHORT).show()
                } else if (!isDestroyed) {
                    openGallery(f.name)
                }
            }
        }.start()
    }

    private fun openGallery(fileName: String) {
        startActivity(Intent(this, PreviewActivity::class.java).putExtra("gallery", fileName))
    }

    private fun openPreview(d: Design) {
        startActivity(
            Intent(this, PreviewActivity::class.java)
                .putExtra("id", d.id)
                .putExtra("night", variantNight)
        )
    }

    /** The system shows the live preview with its own Set button; onResume then records it in Recent. */
    private fun openLive(w: LiveWall) {
        Prefs.of(this).edit().putString("live_pending", w.component.flattenToString()).apply()
        try {
            startActivity(
                Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, w.component)
            )
        } catch (t: Throwable) {
            Log2.e("live wallpaper picker failed", t)
            Toast.makeText(this, "Could not open the live wallpaper preview", Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val REQ_PICK = 7
    }
}

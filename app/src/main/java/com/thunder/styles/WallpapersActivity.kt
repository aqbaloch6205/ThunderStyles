package com.thunder.styles

import android.app.Activity
import android.content.Intent
import android.graphics.Outline
import android.graphics.Typeface
import android.os.Bundle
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

class WallpapersActivity : Activity() {
    private var variantNight = false
    private lateinit var pal: Pal
    private val bound = ArrayList<Pair<Tile, Design>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_page_in, R.anim.oem_page_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_page_back_in, R.anim.oem_page_out)

        val uiNight = isNight(this)
        variantNight = uiNight
        pal = Pal(uiNight)
        val designs = WallRepo.load()

        // soft colour glow at the back; the top bar and the sections frost over it
        val root = FrameLayout(this)
        root.addView(Aurora(this, uiNight), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            content.setPadding(0, b.top, 0, b.bottom)
            WindowInsets.CONSUMED
        }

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
        bar.addView(TextView(this).apply {
            text = "Wallpapers"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val variant = Segment(this, listOf("Light", "Dark"), pal, false) { i ->
            variantNight = i == 1
            bound.forEach { (t, d) -> t.bind(d, variantNight, fade = true) }
        }
        variant.applyColors(if (uiNight) 0x2EFFFFFF else 0x14000000, pal.text)
        variant.select(if (variantNight) 1 else 0, false)
        bar.addView(TextView(this).apply {
            text = "Gallery"
            setTextColor(pal.text)
            background = FrostDrawable(this@WallpapersActivity, uiNight, 22)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener { startActivityForResult(Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*"), 7) }
            pressScale()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
        bar.addView(variant)
        content.addView(bar)

        if (designs.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "No wallpapers found.\n\nThe ROM keeps them in:\n${WallRepo.ROM_ROOT}\n\n" +
                    "Quick test without flashing (adb push the folder):\n${WallRepo.DEV_ROOT}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(pal.sub)
                setPadding(dp(24), dp(32), dp(24), dp(24))
            })
            setContentView(root)
            barsFor(uiNight)
            return
        }

        // ---- one frosted section per category, posters scroll sideways ----
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(28))
        }
        val sections = ArrayList<View>()
        for ((cat, list) in designs.groupBy { it.category }) {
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
                text = cat.replace('_', ' ')
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(pal.text)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            head.addView(TextView(this).apply {
                text = if (list.size == 1) "1 design" else "${list.size} designs"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(pal.sub)
                background = rounded(if (uiNight) 0x24FFFFFF else 0x12000000, 100)
                setPadding(dp(10), dp(4), dp(10), dp(4))
            })
            card.addView(head)

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(14), 0, dp(2), dp(14))
            }
            for (d in list) {
                val t = Tile(this, pal, false)
                t.bind(d, variantNight)
                t.setOnClickListener { openPreview(d) }
                t.pressScale()
                bound.add(t to d)
                row.addView(t, LinearLayout.LayoutParams(dp(112), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = dp(12)
                })
            }
            card.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                overScrollMode = View.OVER_SCROLL_NEVER
                addView(row)
            })
            col.addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) })
            sections.add(card)
        }
        content.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(col)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        barsFor(uiNight)

        // sections rise in one after another
        sections.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = dp(28).toFloat()
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(120L + i * 55L).setDuration(520).setInterpolator(Motion.fluid).start()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (requestCode != 7 || resultCode != RESULT_OK) return
        val targets = intArrayOf(Applier.HOME, Applier.LOCK, Applier.BOTH)
        val app = applicationContext
        android.app.AlertDialog.Builder(this)
            .setTitle("Set wallpaper on")
            .setItems(arrayOf("Home screen", "Lock screen", "Both")) { _, i ->
                Thread {
                    val ok = try {
                        app.contentResolver.openInputStream(uri)!!.use {
                            android.app.WallpaperManager.getInstance(app).setStream(it, null, true, targets[i])
                        }
                        // otherwise "Auto light / dark" would replace the picked photo
                        Prefs.of(app).edit().putBoolean("auto_on", false).apply()
                        true
                    } catch (t: Throwable) {
                        Log2.e("gallery wallpaper failed", t)
                        false
                    }
                    runOnUiThread { android.widget.Toast.makeText(app, if (ok) "Wallpaper set" else "Could not set wallpaper", android.widget.Toast.LENGTH_SHORT).show() }
                }.start()
            }.show()
    }

    private fun openPreview(d: Design) {
        startActivity(
            Intent(this, PreviewActivity::class.java)
                .putExtra("id", d.id)
                .putExtra("night", variantNight)
        )
    }
}

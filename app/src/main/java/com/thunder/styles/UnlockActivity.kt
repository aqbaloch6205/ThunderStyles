package com.thunder.styles

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/**
 * "Unlock style": the lock screen effect (played by SystemUI) and how the home screen settles in afterwards (played by
 * the launcher). Tap a tile = pick it; the value goes to Settings.System, where the engine reads it live.
 */
class UnlockActivity : Activity() {
    private lateinit var pal: Pal
    private var night = false

    private class T(val group: Int, val index: Int, val box: View, val label: TextView, val frame: GradientDrawable, val loop: Loop)

    private val tiles = ArrayList<T>()
    private var pickedStyle = UnlockStyle.DEFAULT
    private var pickedSettle = UnlockSettle.DEFAULT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.oem_page_in, R.anim.oem_page_behind)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.oem_page_back_in, R.anim.oem_page_out)

        night = isNight(this)
        pal = Pal(night)
        pickedStyle = read(UnlockKeys.STYLE, UnlockStyle.DEFAULT, UnlockStyle.COUNT)
        pickedSettle = read(UnlockKeys.SETTLE, UnlockSettle.DEFAULT, UnlockSettle.COUNT)

        val root = FrameLayout(this)
        root.addView(Aurora(this, night), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            content.setPadding(0, b.top, 0, b.bottom)
            WindowInsets.CONSUMED
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }
        bar.addView(FrameLayout(this).apply {
            background = FrostDrawable(this@UnlockActivity, night, 22)
            setOnClickListener { finish() }
            pressScale()
            addView(Glyph(this@UnlockActivity, "back", pal.text), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(TextView(this).apply {
            text = "Unlock style"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(bar)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(28))
        }
        col.addView(section("Lock screen effect", "Plays when the screen unlocks", GROUP_STYLE, UnlockStyle.ORDER, UnlockStyle.NAMES, UnlockStyle.TAGS),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
        col.addView(section("Home after unlock", "How the icons settle in, with any effect above", GROUP_SETTLE, UnlockSettle.ORDER, UnlockSettle.NAMES, UnlockSettle.TAGS),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
        col.addView(durationCard(),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(col)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        barsFor(night)
        refreshSelection(false)
    }

    override fun onDestroy() {
        tiles.forEach { it.loop.stop() }
        tiles.clear()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // the permission screen may have been used: nothing to redo, but keep the ticks in sync with the stored values
        pickedStyle = read(UnlockKeys.STYLE, UnlockStyle.DEFAULT, UnlockStyle.COUNT)
        pickedSettle = read(UnlockKeys.SETTLE, UnlockSettle.DEFAULT, UnlockSettle.COUNT)
        if (tiles.isNotEmpty()) refreshSelection(false)
    }

    private fun read(key: String, def: Int, count: Int): Int =
        try { Settings.System.getInt(contentResolver, key, def).coerceIn(0, count - 1) } catch (_: Throwable) { def }

    private fun section(title: String, sub: String, group: Int, ids: IntArray, names: Array<String>, tags: Array<String>): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = FrostDrawable(this@UnlockActivity, night, 28)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat())
            }
        }
        card.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(20), dp(16), dp(20), 0)
        })
        card.addView(TextView(this).apply {
            text = sub
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.sub)
            setPadding(dp(20), dp(2), dp(20), dp(12))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            setPadding(dp(16), 0, dp(16), 0)
        }
        for (i in ids) {
            val t = tile(group, i, names[i], tags[i])
            tiles += t
            row.addView(t.box, LinearLayout.LayoutParams(dp(TILE_W), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(12) })
        }
        val strip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            addView(row)
        }
        card.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(18) })
        // scroll the picked tile into the middle
        strip.post {
            val b = tiles.firstOrNull { it.group == group && it.index == pickedOf(group) }?.box ?: return@post
            strip.scrollTo((row.paddingLeft + b.left + b.width / 2 - strip.width / 2).coerceAtLeast(0), 0)
        }
        return card
    }

    private fun tile(group: Int, index: Int, name: String, tag: String): T {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true
            clipChildren = false
        }
        val frame = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(if (night) 0x28FFFFFF else 0x24283C58)
        }
        val preview: View = if (group == GROUP_STYLE) UnlockPreview(this, index) else SettlePreview(this, index)
        val holder = FrameLayout(this).apply {
            background = frame
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        holder.addView(preview, FrameLayout.LayoutParams(dp(TILE_W - 10), dp(PREVIEW_H)))
        box.addView(holder, LinearLayout.LayoutParams(dp(TILE_W), ViewGroup.LayoutParams.WRAP_CONTENT))
        val label = TextView(this).apply {
            text = name
            setTextColor(pal.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER_HORIZONTAL
            maxLines = 1
        }
        box.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        if (tag.isNotEmpty()) {
            box.addView(TextView(this).apply {
                text = tag
                setTextColor(pal.accent)
                alpha = 0.85f
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                gravity = Gravity.CENTER_HORIZONTAL
                maxLines = 1
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(1) })
        }
        box.pressScale()
        box.setOnClickListener { pick(group, index) }
        (preview as Loop).start()
        return T(group, index, box, label, frame, preview as Loop)
    }

    /** Writes a Settings.System int; when that is not allowed, sends the person to the permission screen. */
    private fun put(key: String, value: Int): Boolean {
        val ok = try { Settings.System.putInt(contentResolver, key, value) } catch (_: Throwable) { false }
        if (!ok) {
            // a debug-signed install has no WRITE_SETTINGS until the person allows it (the platform-signed ROM build has it)
            Toast.makeText(this, "Allow \"Modify system settings\" for this app, then try again", Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            } catch (_: Throwable) {
            }
        }
        return ok
    }

    private fun readFloat(key: String, def: Int): Float =
        try { Settings.System.getFloat(contentResolver, key, def.toFloat()) } catch (_: Throwable) { def.toFloat() }

    /** The "Duration" card: how long the lock screen effect and the home settle take (steps of 50 ms). */
    private fun durationCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = FrostDrawable(this@UnlockActivity, night, 28)
            setPadding(0, 0, 0, dp(14))
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat())
            }
        }
        card.addView(TextView(this).apply {
            text = "Duration"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.text)
            setPadding(dp(20), dp(16), dp(20), 0)
        })
        card.addView(TextView(this).apply {
            text = "Longer = slower and softer, shorter = snappier"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(pal.sub)
            setPadding(dp(20), dp(2), dp(20), dp(4))
        })
        card.addView(slider("Lock screen effect", UnlockKeys.DURATION, UnlockKeys.DEFAULT_DURATION, 500, 3000))
        card.addView(slider("Home after unlock", UnlockKeys.SETTLE_DURATION, UnlockKeys.DEFAULT_SETTLE_DURATION, 300, 2000))
        return card
    }

    private fun slider(title: String, key: String, def: Int, min: Int, max: Int): View {
        val step = 50
        val lo = min / step
        val hi = max / step
        val cur = (readFloat(key, def) / step).toInt().coerceIn(lo, hi)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(10), dp(20), 0)
        }
        val value = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.accent)
            gravity = Gravity.END
        }
        fun show(v: Int) { value.text = String.format(java.util.Locale.US, "%.2f s", v * step / 1000f) }
        show(cur)
        line.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(pal.text)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(value)
        box.addView(line)
        val tint = ColorStateList.valueOf(pal.accent)
        box.addView(GlassSlider(this).apply {
            this.max = hi - lo
            progress = cur - lo
            progressTintList = tint
            thumbTintList = tint
            setPadding(dp(20), dp(8), dp(20), dp(4))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) = show(p + lo)
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {
                    if (put(key, (sb.progress + lo) * step)) {
                        window.decorView.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        Log2.i("unlock duration: $key=${(sb.progress + lo) * step}")
                    }
                }
            })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return box
    }

    private fun pick(group: Int, index: Int) {
        val key = if (group == GROUP_STYLE) UnlockKeys.STYLE else UnlockKeys.SETTLE
        if (!put(key, index)) return
        Log2.i("unlock pick: ${if (group == GROUP_STYLE) "style" else "settle"}=$index")
        if (group == GROUP_STYLE) pickedStyle = index else pickedSettle = index
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        refreshSelection(true)
        tiles.firstOrNull { it.group == group && it.index == index }?.loop?.replay()
    }

    private fun pickedOf(group: Int) = if (group == GROUP_STYLE) pickedStyle else pickedSettle

    private fun refreshSelection(animate: Boolean) {
        for (t in tiles) {
            val on = t.index == pickedOf(t.group)
            t.frame.setStroke(if (on) dp(3) else 0, pal.accent)
            t.label.setTextColor(if (on) pal.accent else pal.text)
            t.label.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            if (animate && on) {
                t.box.animate().cancel()
                t.box.scaleX = 0.92f
                t.box.scaleY = 0.92f
                t.box.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.4f)).start()
            }
        }
    }

    private companion object {
        const val GROUP_STYLE = 0
        const val GROUP_SETTLE = 1
        const val TILE_W = 96
        const val PREVIEW_H = 128
    }
}

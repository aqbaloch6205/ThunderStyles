package com.thunder.styles.edit

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.thunder.styles.dp
import com.thunder.styles.pressScale
import com.thunder.styles.rounded

/** The "+ Add" sheet: every element the composition system can place, grouped. */
internal object ElementPicker {

    fun show(a: Activity, onPick: (ElementCatalog.Entry) -> Unit) {
        val dialog = Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val column = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(20))
        }
        column.addView(TextView(a).apply {
            text = "Add element"
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(a.dp(4), 0, 0, a.dp(8))
        })
        ElementCatalog.groups.forEach { group ->
            column.addView(TextView(a).apply {
                text = group.title
                textSize = 13f
                setTextColor(0xB3FFFFFF.toInt())
                setPadding(a.dp(4), a.dp(14), 0, a.dp(6))
            })
            val grid = GridLayout(a).apply { columnCount = COLUMNS }
            group.entries.forEach { entry ->
                val chip = TextView(a).apply {
                    text = entry.title
                    textSize = 14f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = a.rounded(0x33FFFFFF, 18)
                    setPadding(a.dp(8), a.dp(12), a.dp(8), a.dp(12))
                    setOnClickListener {
                        dialog.dismiss()
                        onPick(entry)
                    }
                    pressScale()
                }
                val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                    width = 0
                    setMargins(a.dp(3), a.dp(3), a.dp(3), a.dp(3))
                }
                grid.addView(chip, lp)
            }
            column.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        dialog.setContentView(ScrollView(a).apply { addView(column) })
        dialog.window?.apply {
            setBackgroundDrawable(a.rounded(0xF2171A26.toInt(), 28))
            setLayout((a.resources.displayMetrics.widthPixels * 0.92f).toInt(), (a.resources.displayMetrics.heightPixels * 0.78f).toInt())
        }
        dialog.show()
    }

    private const val COLUMNS = 3
}

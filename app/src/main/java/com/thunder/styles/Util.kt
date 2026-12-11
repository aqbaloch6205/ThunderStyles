package com.thunder.styles

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.util.Log

internal object Log2 {
    const val TAG = "ThunderStyles"
    fun i(m: String) { Log.i(TAG, m) }
    fun e(m: String, t: Throwable? = null) { if (t == null) Log.e(TAG, m) else Log.e(TAG, m, t) }
}

internal object Prefs {
    fun of(c: Context): SharedPreferences = c.getSharedPreferences("styles", Context.MODE_PRIVATE)
}

internal fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

internal fun Context.rounded(color: Int, radiusDp: Int): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

internal fun isNight(c: Context): Boolean =
    (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/** Colours of the app UI (follows the system light / dark theme). */
internal class Pal(val night: Boolean) {
    val bg = if (night) 0xFF0A0A0D.toInt() else 0xFFF1F3F9.toInt()
    val card = if (night) 0xFF1B1C21.toInt() else 0xFFFFFFFF.toInt()
    val text = if (night) 0xFFF6F7FB.toInt() else 0xFF0E1016.toInt()
    // sub text: higher contrast than before (>= 4.5:1 on the frosted cards)
    val sub = if (night) 0xFFB4BBCB.toInt() else 0xFF4A5164.toInt()
    val chip = if (night) 0xFF1E212B.toInt() else 0xFFE4E8F1.toInt()
    val accent = 0xFF4C6EF5.toInt()
}

internal fun android.app.Activity.barsFor(night: Boolean) {
    val m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
        android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    // decorView first: window.insetsController is null until the decor exists (it used to be created by actionBar?.hide())
    window.decorView.windowInsetsController?.setSystemBarsAppearance(if (night) 0 else m, m)
}

internal fun blend(a: Int, b: Int, t: Float): Int =
    android.animation.ArgbEvaluator().evaluate(t, a, b) as Int

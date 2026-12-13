package com.thunder.styles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.thunder.lock.data.mapper.HookReportJsonMapper
import com.thunder.lock.domain.model.ClockFrame

/** Saves where the engine really put the clock on the lock screen, as fractions of the screen. */
class LockFrameReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val report = intent.getStringExtra("report")?.let(HookReportJsonMapper::fromJson) ?: return
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        report.largeFrame?.let { edit.putString("large", "${it.left},${it.top},${it.width}") }
        report.smallFrame?.let { edit.putString("small", "${it.left},${it.top},${it.width}") }
        edit.apply()
    }

    companion object {
        private const val PREFS = "lock_frames"

        fun frame(context: Context, large: Boolean): ClockFrame? {
            val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(if (large) "large" else "small", null) ?: return null
            val v = saved.split(',').mapNotNull { it.toFloatOrNull() }
            if (v.size != 3 || v[2] !in 0.1f..1.5f) return null
            return ClockFrame(left = v[0], top = v[1], width = v[2])
        }
    }
}

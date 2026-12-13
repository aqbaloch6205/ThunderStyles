package com.thunder.styles.feed

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.thunder.lock.data.source.PrefKeys
import com.thunder.styles.LockPrefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Steps today from the step counter sensor (no Health Connect on the ROM). Blocking, background thread only. */
class StepsFeed(private val context: Context) {

    private val prefs = context.getSharedPreferences("feed_steps", Context.MODE_PRIVATE)

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun publish() {
        val counter = counter() ?: return
        val today = DAY_FORMAT.format(Date())
        val last = prefs.getFloat(LAST, -1f)
        var base = prefs.getFloat(BASE, counter)
        when {
            prefs.getString(DAY, null) != today -> base = if (last in 0f..counter) last else 0f
            last > counter -> base -= last
        }
        val steps = (counter - base).toInt().coerceAtLeast(0)
        prefs.edit().putString(DAY, today).putFloat(BASE, base).putFloat(LAST, counter).apply()
        if (LockPrefs.int(context, PrefKeys.STEPS_TODAY, -1) != steps) LockPrefs.putInt(context, PrefKeys.STEPS_TODAY, steps)
    }

    private fun counter(): Float? {
        if (!hasPermission()) return null
        val manager = context.getSystemService(SensorManager::class.java) ?: return null
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        val latch = CountDownLatch(1)
        var value: Float? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                manager.unregisterListener(this)
                value = event.values.firstOrNull()
                latch.countDown()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        if (!latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) manager.unregisterListener(listener)
        return value
    }

    private companion object {
        const val DAY = "steps_day"
        const val BASE = "steps_base"
        const val LAST = "steps_last"
        const val TIMEOUT_MS = 5_000L
        val DAY_FORMAT = SimpleDateFormat("yyyyMMdd", Locale.US)
    }
}

package com.thunder.styles.edit

import android.content.Context
import com.thunder.lock.data.mapper.CalendarJsonMapper
import com.thunder.lock.data.mapper.WeatherJsonMapper
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.BluetoothBattery
import com.thunder.lock.domain.model.BluetoothKind
import com.thunder.lock.domain.model.CalendarEvent
import com.thunder.lock.domain.model.FaceData
import com.thunder.lock.domain.model.HourlyPoint
import com.thunder.lock.domain.model.WeatherSnapshot
import com.thunder.styles.LockPrefs

/**
 * What the editor's preview shows inside weather / media / battery elements: the real feed when it exists
 * (weather, calendar, steps are written by `feed`), otherwise sample values so every element is visible.
 */
internal object EditorData {

    fun build(c: Context): FaceData {
        val now = System.currentTimeMillis()
        val weather = WeatherJsonMapper.fromJson(LockPrefs.string(c, PrefKeys.WEATHER_JSON)) ?: sampleWeather(now)
        val events = CalendarJsonMapper.fromJson(LockPrefs.string(c, PrefKeys.CALENDAR_JSON)).ifEmpty {
            listOf(CalendarEvent("Team sync", now + 3_600_000L, now + 5_400_000L, false, ""))
        }
        val steps = LockPrefs.int(c, PrefKeys.STEPS_TODAY, -1).takeIf { it >= 0 } ?: 6420
        return FaceData(
            weather = weather,
            batteryLevel = 76,
            charging = false,
            nextAlarm = now + 8 * 3_600_000L,
            use24Hour = android.text.format.DateFormat.is24HourFormat(c),
            mediaTitle = "Midnight City",
            mediaArtist = "Thunder",
            mediaPlaying = true,
            notificationCount = 3,
            events = events,
            steps = steps,
            dataUsageBytes = 1_800_000_000L,
            bluetooth = listOf(BluetoothBattery("00:00", "Buds", BluetoothKind.entries.first(), 82))
        )
    }

    private fun sampleWeather(now: Long): WeatherSnapshot = WeatherSnapshot(
        temperature = 24, high = 28, low = 17, conditionCode = 1, condition = "Mostly sunny", isDay = true, humidity = 48,
        wind = 12, windUnit = "km/h", location = "Your city", metric = true, timestamp = now,
        sunrises = listOf(now - 6 * 3_600_000L), sunsets = listOf(now + 5 * 3_600_000L), uvIndex = 5f,
        hourly = List(6) { HourlyPoint(now + it * 3_600_000L, 24 - it, 1, true) }
    )
}

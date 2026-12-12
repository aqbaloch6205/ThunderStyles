package com.thunder.lock.engine.render

import android.text.format.DateFormat
import com.thunder.lock.domain.model.FaceData
import com.thunder.lock.domain.model.FaceLayer
import com.thunder.lock.domain.model.FaceLayerType
import java.util.Calendar
import java.util.Locale

internal object TextTokens {

    private val TOKEN = Regex("""\{([^{}]+)\}""")

    private val DATA = mapOf(
        "temp" to FaceLayerType.WEATHER_TEMP,
        "condition" to FaceLayerType.WEATHER_CONDITION,
        "highlow" to FaceLayerType.WEATHER_HIGH_LOW,
        "humidity" to FaceLayerType.WEATHER_HUMIDITY,
        "wind" to FaceLayerType.WEATHER_WIND,
        "city" to FaceLayerType.WEATHER_LOCATION,
        "battery" to FaceLayerType.BATTERY_LEVEL,
        "steps" to FaceLayerType.STEPS,
        "data" to FaceLayerType.DATA_USAGE,
        "alarm" to FaceLayerType.ALARM_TIME,
        "charging" to FaceLayerType.CHARGE_STATUS,
        "sun" to FaceLayerType.SUN_TIME,
        "uv" to FaceLayerType.UV_INDEX,
        "song" to FaceLayerType.MEDIA_TITLE,
        "artist" to FaceLayerType.MEDIA_ARTIST,
        "notifications" to FaceLayerType.NOTIFICATION_COUNT,
        "event" to FaceLayerType.EVENT_TITLE,
        "event_time" to FaceLayerType.EVENT_TIME
    )

    private val WORD_KEYS = setOf(
        "hour_word", "hour_word_24", "minute_word", "time_words", "time_words_24", "fuzzy_time", "fuzzy_lead", "fuzzy_hour"
    )

    private fun words(key: String, calendar: Calendar, phrases: WordPhrases): String? {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val locale = Locale.getDefault()
        return when (key) {
            "hour_word" -> WordTime.hour(hour, locale)
            "hour_word_24" -> WordTime.hour24(hour, locale)
            "minute_word" -> WordTime.minute(minute, locale)
            "time_words" -> WordTime.time(hour, minute, locale)
            "time_words_24" -> WordTime.time24(hour, minute, phrases, locale)
            "fuzzy_time" -> WordTime.fuzzy(hour, minute, phrases, locale)
            "fuzzy_lead" -> WordTime.fuzzyLead(hour, minute, phrases, locale)
            "fuzzy_hour" -> WordTime.fuzzyHour(hour, minute, phrases, locale)
            else -> null
        }
    }

    fun usesSeconds(layer: FaceLayer): Boolean = when (layer.type) {
        FaceLayerType.DATE -> patternHasSeconds(layer.format)
        FaceLayerType.TEXT -> TOKEN.findAll(layer.format).any { match ->
            val key = match.groupValues[1].trim().lowercase()
            key !in WORD_KEYS && key !in DATA && patternHasSeconds(match.groupValues[1])
        }
        else -> false
    }

    private fun patternHasSeconds(pattern: String): Boolean {
        var quoted = false
        pattern.forEach { char ->
            when {
                char == '\'' -> quoted = !quoted
                !quoted && char == 's' -> return true
            }
        }
        return false
    }

    fun expand(format: String, calendar: Calendar, data: FaceData, phrases: WordPhrases, dataPhrases: DataPhrases): String {
        if ('{' !in format) return format
        return TOKEN.replace(format) { match ->
            val key = match.groupValues[1].trim()
            words(key.lowercase(), calendar, phrases)
                ?: DATA[key.lowercase()]?.let { type -> FaceValues.text(FaceLayer(id = "", type = type), data, dataPhrases).orEmpty() }
                ?: runCatching { DateFormat.format(key, calendar).toString() }.getOrDefault(match.value)
        }
    }
}

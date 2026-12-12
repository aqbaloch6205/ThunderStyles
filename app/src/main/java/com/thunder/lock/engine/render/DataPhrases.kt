package com.thunder.lock.engine.render

import android.content.res.Resources
import com.thunder.lock.engine.str

internal data class DataPhrases(
    val charging: String,
    val charged: String,
    val chargingLeft: String,
    val hoursMinutes: String,
    val minutes: String,
    val noAlarm: String,
    val notCharging: String,
    val sunrise: String,
    val sunset: String,
    val uv: String,
    val noMedia: String,
    val noLyrics: String,
    val noEvents: String,
    val allDay: String,
    val happeningNow: String,
    val inMinutes: String,
    val tomorrow: String,
    val noDevice: String
) {
    companion object {
        fun from(resources: Resources): DataPhrases = DataPhrases(
            charging = resources.str("data_charging"),
            charged = resources.str("data_charged"),
            chargingLeft = resources.str("data_charging_left"),
            hoursMinutes = resources.str("data_hours_minutes"),
            minutes = resources.str("data_minutes"),
            noAlarm = resources.str("data_no_alarm"),
            notCharging = resources.str("data_not_charging"),
            sunrise = resources.str("data_sunrise"),
            sunset = resources.str("data_sunset"),
            uv = resources.str("data_uv"),
            noMedia = resources.str("data_no_media"),
            noLyrics = resources.str("data_no_lyrics"),
            noEvents = resources.str("data_no_events"),
            allDay = resources.str("data_all_day"),
            happeningNow = resources.str("data_happening_now"),
            inMinutes = resources.str("data_in_minutes"),
            tomorrow = resources.str("data_tomorrow"),
            noDevice = resources.str("data_no_device")
        )
    }
}

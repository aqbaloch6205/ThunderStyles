package com.thunder.styles.edit

import com.thunder.lock.domain.model.ElementKind

/** What the "+ Add" sheet offers, in groups. Image and Text have their own flow (picker / text box). */
internal object ElementCatalog {

    class Entry(val kind: ElementKind?, val title: String, val special: Special? = null)

    enum class Special { TEXT, IMAGE }

    class Group(val title: String, val entries: List<Entry>)

    private fun e(kind: ElementKind, title: String) = Entry(kind, title)

    val groups: List<Group> = listOf(
        Group("Clock", listOf(
            e(ElementKind.TIME, "Clock"), e(ElementKind.HOURS, "Hours"), e(ElementKind.MINUTES, "Minutes"),
            e(ElementKind.HOUR_TENS, "Hour tens"), e(ElementKind.HOUR_ONES, "Hour ones"),
            e(ElementKind.MINUTE_TENS, "Minute tens"), e(ElementKind.MINUTE_ONES, "Minute ones"),
            e(ElementKind.DATE, "Date"), e(ElementKind.HANDS, "Hands")
        )),
        Group("Basics", listOf(
            Entry(ElementKind.TEXT, "Text", Special.TEXT), e(ElementKind.ICON, "Icon"),
            Entry(ElementKind.IMAGE, "Image", Special.IMAGE), e(ElementKind.CARD, "Card"),
            e(ElementKind.RING, "Ring"), e(ElementKind.BAR, "Bar"), e(ElementKind.SPACER, "Spacer")
        )),
        Group("Weather", listOf(
            e(ElementKind.TEMPERATURE, "Temperature"), e(ElementKind.WEATHER_ICON, "Weather icon"), e(ElementKind.CONDITION, "Condition"),
            e(ElementKind.HIGH_LOW, "High / low"), e(ElementKind.HUMIDITY, "Humidity"), e(ElementKind.SUN_TIME, "Sun time"),
            e(ElementKind.SUN_ICON, "Sun icon"), e(ElementKind.UV, "UV index"), e(ElementKind.HOURLY_TEMP, "Hourly temp"),
            e(ElementKind.HOURLY_ICON, "Hourly icon"), e(ElementKind.HOURLY_TIME, "Hourly time")
        )),
        Group("Phone", listOf(
            e(ElementKind.BATTERY, "Battery"), e(ElementKind.BATTERY_ICON, "Battery icon"), e(ElementKind.STEPS, "Steps"),
            e(ElementKind.DATA_USAGE, "Data usage"), e(ElementKind.ALARM, "Alarm"), e(ElementKind.ALARM_ICON, "Alarm icon"),
            e(ElementKind.CHARGING, "Charging"), e(ElementKind.CHARGE_ICON, "Charge icon"),
            e(ElementKind.NOTIFICATIONS, "Notifications"), e(ElementKind.NOTIFICATION_ICON, "Notification icon"),
            e(ElementKind.TILE, "Tile")
        )),
        Group("Media", listOf(
            e(ElementKind.MEDIA_TITLE, "Song"), e(ElementKind.MEDIA_ARTIST, "Artist"), e(ElementKind.MEDIA_ICON, "Media icon"),
            e(ElementKind.MEDIA_CONTROL, "Controls"), e(ElementKind.MEDIA_ART, "Album art"),
            e(ElementKind.LYRICS, "Lyrics"), e(ElementKind.LYRICS_NEXT, "Next lyric")
        )),
        Group("Calendar & Bluetooth", listOf(
            e(ElementKind.EVENT_TITLE, "Event"), e(ElementKind.EVENT_TIME, "Event time"), e(ElementKind.EVENT_ICON, "Event icon"),
            e(ElementKind.BLUETOOTH_NAME, "Bluetooth name"), e(ElementKind.BLUETOOTH_LEVEL, "Bluetooth level"),
            e(ElementKind.BLUETOOTH_ICON, "Bluetooth icon")
        ))
    )
}

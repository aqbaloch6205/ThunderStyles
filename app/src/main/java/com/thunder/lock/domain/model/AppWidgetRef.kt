package com.thunder.lock.domain.model

import java.util.UUID

data class AppWidgetRef(val key: String, val provider: String) {

    val spec: String
        get() = "$key$SEPARATOR$provider"

    val previewId: String
        get() = PREVIEW_PREFIX + provider

    companion object {
        const val PREVIEW_PREFIX = "appwidget:"
        private const val SEPARATOR = '|'
        private const val KEY_LENGTH = 16

        fun parse(format: String): AppWidgetRef? {
            val key = format.substringBefore(SEPARATOR, "")
            val provider = format.substringAfter(SEPARATOR, "")
            return if (key.isEmpty() || provider.isEmpty()) null else AppWidgetRef(key, provider)
        }

        fun create(provider: String): AppWidgetRef = AppWidgetRef(newKey(), provider)

        fun newKey(): String = UUID.randomUUID().toString().replace("-", "").take(KEY_LENGTH)

        fun keysOf(faces: Iterable<ClockFace>): Set<String> =
            faces.flatMapTo(HashSet()) { face -> face.layers.mapNotNull { if (it.isAppWidget) parse(it.format)?.key else null } }
    }
}

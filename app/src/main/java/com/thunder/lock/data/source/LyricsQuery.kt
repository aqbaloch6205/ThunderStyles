package com.thunder.lock.data.source

internal data class LyricsQuery(
    val title: String,
    val artist: String?,
    val strict: Boolean
)

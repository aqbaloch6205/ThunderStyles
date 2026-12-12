package com.thunder.lock.data.source

import com.thunder.lock.domain.model.Lyrics

data class OnlineLyricsMatch(
    val lyrics: Lyrics,
    val exact: Boolean
)

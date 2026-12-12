package com.thunder.lock.data.source

import com.thunder.lock.domain.model.LyricsVersion

internal data class OnlineLyricsCandidate(
    val version: LyricsVersion,
    val gapSeconds: Double?
)

package com.thunder.lock.engine.render

import com.thunder.lock.domain.model.FaceData
import com.thunder.lock.domain.model.FaceLayerType
import com.thunder.lock.domain.model.LyricLine

internal object LyricText {

    private var floorKey: String? = null
    private var floor = 0L

    fun position(data: FaceData, now: Long): Long {
        val raw = data.lyricClock?.positionAt(now) ?: return 0L
        val key = data.lyrics?.key
        if (key != floorKey || raw >= floor || floor - raw > SEEK_BACK_MS) {
            floorKey = key
            floor = raw
            return raw
        }
        return floor
    }

    fun line(type: FaceLayerType, data: FaceData, now: Long): LyricLine? {
        val lyrics = data.lyrics ?: return null
        val index = lyrics.indexAt(position(data, now))
        return if (type == FaceLayerType.LYRIC_NEXT) lyrics.lines.getOrNull(index + 1) else lyrics.lines.getOrNull(index)
    }

    fun sung(line: LyricLine, position: Long): Float {
        val text = line.text
        if (position <= line.start) return 0f
        if (line.words.isEmpty()) {
            val span = line.end - line.start
            if (span <= 0L) return text.length.toFloat()
            return ((position - line.start).toFloat() / span).coerceIn(0f, 1f) * text.length
        }
        var cursor = 0
        line.words.forEach { word ->
            val token = word.text.trim()
            val at = if (token.isEmpty()) cursor else text.indexOf(token, cursor, ignoreCase = true).takeIf { it >= 0 } ?: cursor
            val end = (at + token.length).coerceAtMost(text.length)
            if (position < word.start) return cursor.toFloat()
            if (position < word.end && word.end > word.start) {
                return at + (end - at) * ((position - word.start).toFloat() / (word.end - word.start))
            }
            cursor = end
        }
        return text.length.toFloat()
    }

    private const val SEEK_BACK_MS = 800L
}

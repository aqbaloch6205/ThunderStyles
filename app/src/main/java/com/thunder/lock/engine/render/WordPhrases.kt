package com.thunder.lock.engine.render

import android.content.res.Resources
import com.thunder.lock.engine.str
import java.util.Locale

internal data class WordPhrases(
    val language: String,
    val oclock: String,
    val past: String,
    val to: String,
    val quarterPast: String,
    val halfPast: String,
    val quarterTo: String,
    val leadPast: String,
    val leadTo: String,
    val leadQuarterPast: String,
    val leadHalfPast: String,
    val leadQuarterTo: String,
    val hundred: String
) {
    fun numbers(locale: Locale): Locale = if (locale.language == language) locale else Locale.ENGLISH

    companion object {
        fun from(resources: Resources): WordPhrases = WordPhrases(
            language = resources.str("words_language"),
            oclock = resources.str("fuzzy_oclock"),
            past = resources.str("fuzzy_past"),
            to = resources.str("fuzzy_to"),
            quarterPast = resources.str("fuzzy_quarter_past"),
            halfPast = resources.str("fuzzy_half_past"),
            quarterTo = resources.str("fuzzy_quarter_to"),
            leadPast = resources.str("fuzzy_lead_past"),
            leadTo = resources.str("fuzzy_lead_to"),
            leadQuarterPast = resources.str("fuzzy_lead_quarter_past"),
            leadHalfPast = resources.str("fuzzy_lead_half_past"),
            leadQuarterTo = resources.str("fuzzy_lead_quarter_to"),
            hundred = resources.str("words_hundred")
        )
    }
}

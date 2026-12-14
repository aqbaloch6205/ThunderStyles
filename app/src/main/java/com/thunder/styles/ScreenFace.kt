package com.thunder.styles

import com.thunder.lock.data.mapper.ClockFaceJsonMapper
import com.thunder.lock.domain.model.ClockFace
import org.json.JSONException
import org.json.JSONObject

/** The composed clock of a saved screen (the JSON Thunder Lock Styles exports). */
internal object ScreenFace {
    fun face(json: String?): ClockFace? = try {
        json?.takeIf { it.isNotEmpty() }?.let { ClockFaceJsonMapper.fromJson(JSONObject(it).getString("face")) }
    } catch (_: JSONException) {
        null
    }
}

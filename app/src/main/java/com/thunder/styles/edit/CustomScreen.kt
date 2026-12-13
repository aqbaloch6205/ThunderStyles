package com.thunder.styles.edit

import com.thunder.lock.data.mapper.ClockFaceJsonMapper
import com.thunder.lock.data.mapper.CompositionJsonMapper
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.domain.model.ComposedFaces
import org.json.JSONException
import org.json.JSONObject

/**
 * A screen whose clock was edited: the composed face the engine draws, plus the parts it was composed from
 * (clock, element faces, composition) so the editor can open it again and keep adding / removing.
 */
internal object CustomScreen {

    fun encode(session: EditSession): String {
        val parts = session.parts
        val widgets = JSONObject()
        parts.widgets.forEach { (style, face) -> widgets.put(style.toString(), ClockFaceJsonMapper.toJson(face)) }
        return JSONObject()
            .put("face", ClockFaceJsonMapper.toJson(session.face))
            .put("clock", ClockFaceJsonMapper.toJson(parts.clock))
            .put("composition", CompositionJsonMapper.toJson(parts.composition))
            .put("widgets", widgets)
            .toString()
    }

    /** The face the lock screen engine draws (goes to `face_json`). */
    fun face(json: String?): ClockFace? = try {
        json?.takeIf { it.isNotEmpty() }?.let { ClockFaceJsonMapper.fromJson(JSONObject(it).getString("face")) }
    } catch (_: JSONException) {
        null
    }

    fun parts(json: String?): ComposedFaces? = try {
        if (json.isNullOrEmpty()) null else {
            val o = JSONObject(json)
            val clock = ClockFaceJsonMapper.fromJson(o.getString("clock"))
            val w = o.optJSONObject("widgets")
            val widgets = HashMap<Int, ClockFace>()
            w?.keys()?.forEach { k -> k.toIntOrNull()?.let { id -> ClockFaceJsonMapper.fromJson(w.getString(k))?.let { widgets[id] = it } } }
            if (clock == null) null else ComposedFaces(clock, widgets, CompositionJsonMapper.fromJson(o.optString("composition")))
        }
    } catch (_: JSONException) {
        null
    }
}

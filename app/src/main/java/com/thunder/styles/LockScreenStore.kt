package com.thunder.styles

import android.content.Context
import com.thunder.lock.data.mapper.ClockFaceJsonMapper
import com.thunder.lock.data.source.ClockFaces
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.editor.FaceEditor
import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.domain.model.EditScope

internal fun styled(preset: ClockFace, color: String?, size: Int): ClockFace {
    var face = preset
    color?.let { c ->
        val ids = face.layers.map { it.id }
        face = FaceEditor.writeColor(face, ids, EditScope.LARGE, c)
        face = FaceEditor.writeColor(face, ids, EditScope.SMALL, c)
    }
    if (size != 100) face = FaceEditor.scaleGroup(face, { true }, true, size / 100f)
    return face
}

/**
 * Writes one screen into the settings the lock screen engine reads. A screen whose clock was edited carries [custom]
 * (its composed face is what the engine draws, and the parts go back to Thunder Lock Styles.)
 */
internal fun writeScreen(c: Context, preset: ClockFace, index: Int, color: String?, size: Int, custom: String? = null) {
    LockPrefs.putBool(c, PrefKeys.CLOCK_ENABLED, true)
    LockPrefs.putInt(c, PrefKeys.FACE_STYLE, ClockFaces.styleOf(index))
    LockPrefs.putInt(c, "editor_size", size)
    if (color != null) LockPrefs.putString(c, "editor_color", color) else LockPrefs.remove(c, "editor_color")
    val face = ScreenFace.face(custom)
    // older screens (preset / Styles editor) are sent in the same shape, so every screen reaches the engine
    val json = ClockFaceJsonMapper.toJson(face ?: styled(preset, color, size))
    val screen = if (face != null) org.json.JSONObject(custom!!) else org.json.JSONObject()
        .put("face", json).put("clock", json).put("composition", "").put("widgets", org.json.JSONObject())
    if (!screen.has("style")) screen.put("style", ClockFaces.styleOf(index))
    LockStylesBridge.apply(c, screen.toString())
    if (custom != null && face != null) {
        LockPrefs.putString(c, "editor_custom", custom)
        LockPrefs.putString(c, PrefKeys.FACE_JSON, ClockFaceJsonMapper.toJson(face))
        return
    }
    LockPrefs.remove(c, "editor_custom")
    if (color == null && size == 100) LockPrefs.remove(c, PrefKeys.FACE_JSON)
    else LockPrefs.putString(c, PrefKeys.FACE_JSON, ClockFaceJsonMapper.toJson(styled(preset, color, size)))
}

/** Small or screen sized decode of a picture the app owns; ImageDecoder also applies the photo's rotation. */
internal fun picture(path: String, width: Int, soft: Boolean = false): android.graphics.Bitmap? = try {
    android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(java.io.File(path))) { dec, info, _ ->
        if (soft) dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        if (w > width) dec.setTargetSize(width, (info.size.height.toLong() * width / w).toInt())
    }
} catch (e: java.io.IOException) {
    null
}

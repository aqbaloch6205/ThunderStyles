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

/** Writes one screen into the settings the lock screen engine reads. */
internal fun writeScreen(c: Context, preset: ClockFace, index: Int, color: String?, size: Int) {
    LockPrefs.putBool(c, PrefKeys.CLOCK_ENABLED, true)
    LockPrefs.putInt(c, PrefKeys.FACE_STYLE, ClockFaces.styleOf(index))
    LockPrefs.putInt(c, "editor_size", size)
    if (color != null) LockPrefs.putString(c, "editor_color", color) else LockPrefs.remove(c, "editor_color")
    if (color == null && size == 100) LockPrefs.remove(c, PrefKeys.FACE_JSON)
    else LockPrefs.putString(c, PrefKeys.FACE_JSON, ClockFaceJsonMapper.toJson(styled(preset, color, size)))
}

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

/** Small or screen sized decode of a picture the app owns; ImageDecoder also applies the photo's rotation. */
internal fun picture(path: String, width: Int): android.graphics.Bitmap? = try {
    android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(java.io.File(path))) { dec, info, _ ->
        val w = info.size.width
        if (w > width) dec.setTargetSize(width, (info.size.height.toLong() * width / w).toInt())
    }
} catch (e: java.io.IOException) {
    null
}

/**
 * Puts a screen's pictures on the phone. Home is written first so a Lock picture always ends on top of it.
 * Empty Lock follows Home; empty Home leaves the current Home wallpaper alone.
 */
internal fun applyWall(c: Context, lock: String, home: String) {
    val app = c.applicationContext
    val newHome = home.isNotEmpty() && home != LockPrefs.string(app, "home_applied")
    val newLock = lock != (LockPrefs.string(app, "wall_applied") ?: "")
    if (!newHome && !newLock) return
    if (newHome) LockPrefs.putString(app, "home_applied", home)
    LockPrefs.putString(app, "wall_applied", lock)
    Thread {
        try {
            val wm = android.app.WallpaperManager.getInstance(app)
            val system = android.app.WallpaperManager.FLAG_SYSTEM
            val locked = android.app.WallpaperManager.FLAG_LOCK
            if (newHome) picture(home, 1440)?.let { wm.setBitmap(it, null, true, system) }
            if (lock.isEmpty()) wm.clear(locked)
            else picture(lock, 1440)?.let { wm.setBitmap(it, null, true, locked) }
        } catch (e: java.io.IOException) {
            android.util.Log.w("ThunderStyles", "screen wallpaper", e)
        }
    }.start()
}

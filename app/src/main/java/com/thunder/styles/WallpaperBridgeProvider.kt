package com.thunder.styles

import android.app.WallpaperManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process

/**
 * `content://com.thunder.styles.wallpaper`: the one place that sets the system wallpaper. Thunder Lock Styles does not set
 * it any more; it asks here, so two apps never apply (and never run "Auto light / dark") against each other.
 *
 *  - `apply`: extras `dark` (Boolean), `which` (Int, default home + lock), then either
 *      `design` (String, a [Design.id]; `auto` Boolean = follow the theme from now on) or
 *      `file` (ParcelFileDescriptor, a picture of the caller's: a photo or a screen's own wallpaper; auto goes off).
 *    Returns `ok` (Boolean) and `id` (the wallpaper id that is on afterwards).
 *  - `state`: `auto_on`, `auto_id`, `auto_last` (Boolean, last theme applied), `id`, and `design` / `dark` (the design that is on now).
 */
class WallpaperBridgeProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_APPLY && method != METHOD_STATE) return super.call(method, arg, extras)
        enforceCaller()
        val ctx = context ?: return null
        return if (method == METHOD_STATE) state(ctx) else apply(ctx, extras)
    }

    private fun state(ctx: android.content.Context): Bundle {
        val p = Prefs.of(ctx)
        return Bundle().apply {
            putBoolean("auto_on", p.getBoolean("auto_on", false))
            putString("auto_id", p.getString("auto_id", null))
            putBoolean("auto_last", p.getBoolean("auto_last", false))
            val id = wallpaperId(ctx)
            putInt("id", id)
            // the design that is on now (null when the wallpaper was set by something else since)
            putString("design", if (p.getInt("wall_id", -2) == id) p.getString("wall_design", null) else null)
            putBoolean("dark", p.getBoolean("wall_dark", false))
        }
    }

    private fun apply(ctx: android.content.Context, extras: Bundle?): Bundle {
        val out = Bundle()
        if (extras == null) return out.apply { putBoolean("ok", false) }
        val night = extras.getBoolean("dark", false)
        val which = extras.getInt("which", Applier.BOTH)
        val p = Prefs.of(ctx)
        val designId = extras.getString("design")
        var ok = false
        if (designId != null) {
            val d = WallRepo.load().firstOrNull { it.id == designId }
            val f = d?.file(night)
            ok = d != null && f != null && Applier.apply(ctx, f, which)
            if (ok && d != null) {
                if (extras.getBoolean("auto") && d.light != null && d.dark != null) {
                    // same as the Auto light / dark switch of the preview page
                    p.edit().putBoolean("auto_on", true).putString("auto_id", d.id).putBoolean("auto_last", night).apply()
                } else {
                    p.edit().putBoolean("auto_on", false).apply()
                }
                Recents.add(ctx, "d", d.id)
            }
        } else {
            @Suppress("DEPRECATION")
            val pfd = extras.getParcelable<ParcelFileDescriptor>("file")
            if (pfd != null) {
                ok = Applier.applyStream(ctx, ParcelFileDescriptor.AutoCloseInputStream(pfd), which)
                // a picture of the caller's would be replaced by "Auto light / dark" otherwise
                if (ok) p.edit().putBoolean("auto_on", false).apply()
            }
        }
        out.putBoolean("ok", ok)
        out.putInt("id", wallpaperId(ctx))
        return out
    }

    private fun wallpaperId(ctx: android.content.Context): Int {
        val m = WallpaperManager.getInstance(ctx)
        val lock = runCatching { m.getWallpaperId(WallpaperManager.FLAG_LOCK) }.getOrDefault(-1)
        return if (lock > 0) lock else runCatching { m.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1)
    }

    private fun enforceCaller() {
        if (Binder.getCallingUid() == Process.myUid()) return
        if (callingPackage == LOCKSTYLES_PACKAGE) return
        throw SecurityException("Caller not allowed")
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private companion object {
        const val METHOD_APPLY = "apply"
        const val METHOD_STATE = "state"
        const val LOCKSTYLES_PACKAGE = "com.thunder.lockstyles"
    }
}

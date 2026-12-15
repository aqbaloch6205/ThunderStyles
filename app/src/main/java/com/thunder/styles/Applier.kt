package com.thunder.styles

import android.app.Application
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import java.io.File
import java.io.FileInputStream

internal object Applier {
    const val HOME = WallpaperManager.FLAG_SYSTEM
    const val LOCK = WallpaperManager.FLAG_LOCK
    const val BOTH = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK

    /** Blocking: call from a background thread. */
    fun apply(ctx: Context, file: File, which: Int): Boolean {
        return try {
            FileInputStream(file).use { s ->
                WallpaperManager.getInstance(ctx).setStream(s, null, true, which)
            }
            Log2.i("wallpaper set: ${file.path} which=$which")
            record(ctx, file)
            true
        } catch (t: Throwable) {
            Log2.e("set wallpaper failed: ${file.path}", t)
            false
        }
    }

    /**
     * Remembers which design (and which picture of it) is on, with the wallpaper id the system gave it, so another app can
     * tell what is on without guessing. A picture that is not a ROM design clears it.
     */
    private fun record(ctx: Context, file: File?) {
        val m = WallpaperManager.getInstance(ctx)
        val lock = runCatching { m.getWallpaperId(LOCK) }.getOrDefault(-1)
        val id = if (lock > 0) lock else runCatching { m.getWallpaperId(HOME) }.getOrDefault(-1)
        val edit = Prefs.of(ctx).edit().putInt("wall_id", id)
        val design = file?.takeIf { it.path.startsWith(WallRepo.ROM_ROOT) || it.path.startsWith(WallRepo.DEV_ROOT) }
        if (design != null) {
            val dir = design.parentFile
            edit.putString("wall_design", "${dir?.parentFile?.name}/${dir?.name}")
                .putBoolean("wall_dark", design.nameWithoutExtension.endsWith("_Dark", true))
        } else {
            edit.remove("wall_design").remove("wall_dark")
        }
        edit.apply()
    }

    /** Blocking. A picture that comes from another app (Thunder Lock Styles hands its photos over as a file descriptor). */
    fun applyStream(ctx: Context, stream: java.io.InputStream, which: Int): Boolean {
        return try {
            stream.use { WallpaperManager.getInstance(ctx).setStream(it, null, true, which) }
            Log2.i("wallpaper set from stream which=$which")
            record(ctx, null)
            true
        } catch (t: Throwable) {
            Log2.e("set wallpaper from stream failed", t)
            false
        }
    }
}

/** "Auto light / dark": one design, its Light picture by day and its Dark one when the system goes dark. */
internal object AutoTheme {
    fun onNight(ctx: Context, night: Boolean) {
        val p = Prefs.of(ctx)
        if (!p.getBoolean("auto_on", false)) return
        if (p.contains("auto_last") && p.getBoolean("auto_last", false) == night) return
        val id = p.getString("auto_id", null) ?: return
        Thread {
            val f = WallRepo.load().firstOrNull { it.id == id }?.file(night) ?: return@Thread
            if (Applier.apply(ctx, f, Applier.BOTH)) p.edit().putBoolean("auto_last", night).apply()
        }.start()
    }
}

class StylesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // catches up after boot if the theme flipped while the process was not running
        AutoTheme.onNight(this, isNight(this))
        // Lock screen engine settings for SystemUI
        LockPrefs.init(this)
        // weather / calendar / steps for the lock screen clock
        com.thunder.styles.feed.FeedScheduler.start(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val night = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        AutoTheme.onNight(this, night)
    }
}

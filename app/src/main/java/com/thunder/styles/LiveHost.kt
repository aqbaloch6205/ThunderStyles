package com.thunder.styles

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.provider.Settings
import android.view.SurfaceControlViewHost
import android.view.SurfaceView

/** Setting a live wallpaper: our own way first (platform key), the system's dialog as the fallback. */
internal object LiveApply {
    /** Settings.System: 0 = Normal AOD, 1 = Full-screen AOD. The live wallpaper (and later the engine) reads it. */
    const val AOD_KEY = "thunder_live_aod_mode"

    fun aodMode(ctx: Context): Int =
        try { Settings.System.getInt(ctx.contentResolver, AOD_KEY, 0).coerceIn(0, 1) } catch (t: Throwable) { 0 }

    /** false when WRITE_SETTINGS is not granted (debug install): the person can allow it from the Unlock page prompt. */
    fun setAodMode(ctx: Context, mode: Int): Boolean =
        try { Settings.System.putInt(ctx.contentResolver, AOD_KEY, mode) } catch (t: Throwable) { false }

    /**
     * Blocking. Sets [c] on [which] (Applier.HOME / LOCK / BOTH) without any dialog. Needs SET_WALLPAPER_COMPONENT, which
     * only the platform-signed ROM install has (and the hidden method is reachable for a system app). Returns false on a
     * normal / debug install: then use [openSystem].
     */
    fun setDirect(ctx: Context, c: ComponentName, which: Int): Boolean {
        val wm = WallpaperManager.getInstance(ctx)
        try {
            val m = WallpaperManager::class.java.getMethod(
                "setWallpaperComponentWithFlags", ComponentName::class.java, Int::class.javaPrimitiveType
            )
            val r = m.invoke(wm, c, which)
            if (r as? Boolean != false) {
                done(ctx, c)
                return true
            }
        } catch (t: Throwable) {
            Log2.i("setWallpaperComponentWithFlags not available: ${t.javaClass.simpleName}")
        }
        if (which == Applier.BOTH) {
            try {
                WallpaperManager::class.java.getMethod("setWallpaperComponent", ComponentName::class.java).invoke(wm, c)
                done(ctx, c)
                return true
            } catch (t: Throwable) {
                Log2.i("setWallpaperComponent not available: ${t.javaClass.simpleName}")
            }
        }
        return false
    }

    /** The system's own live preview (with its Set button). [consumePending] records the result when we come back. */
    fun openSystem(ctx: Context, c: ComponentName): Boolean {
        Prefs.of(ctx).edit().putString("live_pending", c.flattenToString()).apply()
        return try {
            ctx.startActivity(
                Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, c)
            )
            true
        } catch (t: Throwable) {
            Log2.e("live wallpaper picker failed", t)
            false
        }
    }

    /** After the system dialog: true if the pending live wallpaper really is the current one now (and records it). */
    fun consumePending(ctx: Context): Boolean {
        val p = Prefs.of(ctx)
        val pending = p.getString("live_pending", null) ?: return false
        p.edit().remove("live_pending").apply()
        val cur = try { WallpaperManager.getInstance(ctx).wallpaperInfo?.component?.flattenToString() } catch (t: Throwable) { null }
        if (cur != pending) return false
        ComponentName.unflattenFromString(pending)?.let { done(ctx, it) }
        return true
    }

    private fun done(ctx: Context, c: ComponentName) {
        Recents.add(ctx, "l", c.flattenToString())
        // otherwise "Auto light / dark" would replace the live wallpaper
        Prefs.of(ctx).edit().putBoolean("auto_on", false).apply()
        Log2.i("live wallpaper set: ${c.flattenToString()}")
    }
}

/**
 * Shows a live wallpaper inside our own preview. The live wallpaper APK exports a tiny preview service
 * (`com.thunder.live.PREVIEW`, see README) that draws its scene into a SurfaceControlViewHost; we embed that picture in
 * [surface]. [result] gets true when the live picture is showing, false when it is not available (then the poster stays).
 */
internal class LiveHost(
    private val ctx: Context,
    private val surface: SurfaceView,
    pkg: String,
    private val result: (Boolean) -> Unit
) {
    companion object {
        const val ACTION = "com.thunder.live.PREVIEW"
        const val ATTACH = 1     // Styles -> live: token, w, h, display; replyTo
        const val STATE = 2      // Styles -> live: arg1 = 0 Home, 1 Lock, 2 AOD
        const val DETACH = 3
        const val AOD_MODE = 4   // Styles -> live: arg1 = 0 Normal AOD, 1 Full-screen AOD
        const val PACKAGE = 10   // live -> Styles: "pkg" = SurfacePackage
    }

    private val main = Handler(Looper.getMainLooper())
    private val intent = Intent(ACTION).setPackage(pkg)
    private var svc: Messenger? = null
    private var bound = false
    private var ready = false
    private var told = false
    private var w = 0
    private var h = 0
    private var pack: SurfaceControlViewHost.SurfacePackage? = null

    private val timeout = Runnable { if (!ready) tell(false) }

    private val reply = Messenger(Handler(Looper.getMainLooper()) { m ->
        if (m.what == PACKAGE) {
            val p = try { m.data.getParcelable("pkg", SurfaceControlViewHost.SurfacePackage::class.java) } catch (t: Throwable) { null }
            if (p != null) {
                pack = p
                surface.setChildSurfacePackage(p)
                ready = true
                main.removeCallbacks(timeout)
                tell(true)
            }
        }
        true
    })

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName, b: IBinder) {
            svc = Messenger(b)
            attach()
        }

        override fun onServiceDisconnected(n: ComponentName) {
            svc = null
        }
    }

    private fun tell(ok: Boolean) {
        if (told) return
        told = true
        result(ok)
    }

    fun start(width: Int, height: Int) {
        w = width
        h = height
        bound = try { ctx.bindService(intent, conn, Context.BIND_AUTO_CREATE) } catch (t: Throwable) { false }
        if (!bound) {
            tell(false)
            return
        }
        main.postDelayed(timeout, 3000)
    }

    private fun attach() {
        val token = surface.hostToken
        if (token == null) {
            tell(false)
            return
        }
        val m = Message.obtain(null, ATTACH)
        m.replyTo = reply
        m.data = Bundle().apply {
            putBinder("token", token)
            putInt("w", w)
            putInt("h", h)
            putInt("display", surface.display?.displayId ?: 0)
        }
        try { svc?.send(m) } catch (t: Throwable) { Log2.e("live preview attach failed", t); tell(false) }
    }

    /** 0 = Home, 1 = Lock, 2 = AOD (live wallpapers that do not know states ignore it). */
    fun setState(i: Int) {
        try { svc?.send(Message.obtain(null, STATE, i, 0)) } catch (t: Throwable) { }
    }

    /** 0 = Normal AOD (OEM style), 1 = Full-screen AOD. */
    fun setAodMode(i: Int) {
        try { svc?.send(Message.obtain(null, AOD_MODE, i, 0)) } catch (t: Throwable) { }
    }

    fun stop() {
        main.removeCallbacks(timeout)
        try { svc?.send(Message.obtain(null, DETACH)) } catch (t: Throwable) { }
        pack?.release()
        pack = null
        if (bound) try { ctx.unbindService(conn) } catch (t: Throwable) { }
        bound = false
        svc = null
    }
}

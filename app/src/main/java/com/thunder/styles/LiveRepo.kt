package com.thunder.styles

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.WallpaperInfo
import android.graphics.drawable.Drawable
import android.service.wallpaper.WallpaperService

/** A live wallpaper that is installed on the phone (its own APK). */
internal class LiveWall(val info: WallpaperInfo, val title: String, val author: String?, val desc: String?) {
    val component: ComponentName get() = info.component

    /** Poster picture: `android:thumbnail` of the live wallpaper's xml, else its app icon. A new Drawable each call. */
    fun thumb(pm: PackageManager): Drawable? = try {
        info.loadThumbnail(pm) ?: info.loadIcon(pm)
    } catch (t: Throwable) {
        null
    }
}

/**
 * Live wallpapers are found by themselves: any installed live wallpaper whose package starts with [PREFIX] is listed,
 * nothing to register here. Install the APK (see README) and it shows up on the Live page.
 */
internal object LiveRepo {
    const val PREFIX = "com.thunder.live."
    const val ROM_DIR = "/product/app/"

    fun load(ctx: Context): List<LiveWall> {
        val pm = ctx.packageManager
        val found = try {
            pm.queryIntentServices(
                Intent(WallpaperService.SERVICE_INTERFACE),
                PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
            )
        } catch (t: Throwable) {
            Log2.e("live wallpaper query failed", t)
            emptyList()
        }
        val out = ArrayList<LiveWall>()
        for (ri in found) {
            val si = ri.serviceInfo ?: continue
            if (!si.packageName.startsWith(PREFIX)) continue
            try {
                val info = WallpaperInfo(ctx, ri)
                val author = try { info.loadAuthor(pm)?.toString() } catch (t: Throwable) { null }
                val desc = try { info.loadDescription(pm)?.toString() } catch (t: Throwable) { null }
                out.add(LiveWall(info, info.loadLabel(pm).toString(), author, desc))
            } catch (t: Throwable) {
                Log2.e("bad live wallpaper ${si.packageName}", t)
            }
        }
        return out.sortedBy { it.title.lowercase() }
    }
}

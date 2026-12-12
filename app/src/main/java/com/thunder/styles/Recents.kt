package com.thunder.styles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** One entry of the "Recent" card. kind: "d" = ROM design (ref = Design.id), "g" = gallery photo (ref = file name), "l" = live wallpaper (ref = component). */
internal data class Recent(val kind: String, val ref: String)

/** The last [MAX] wallpapers the user really set (newest first), kept in the app's own prefs. */
internal object Recents {
    const val MAX = 5
    private const val KEY = "recent"

    /** Photos picked from the gallery live here, so Recent can show them again without the picker. */
    fun galleryDir(ctx: Context): File = File(ctx.filesDir, "gallery")

    @Synchronized
    fun list(ctx: Context): List<Recent> {
        val s = Prefs.of(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map { val o = a.getJSONObject(it); Recent(o.getString("k"), o.getString("r")) }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    @Synchronized
    fun add(ctx: Context, kind: String, ref: String) {
        val out = ArrayList<Recent>()
        out.add(Recent(kind, ref))
        for (r in list(ctx)) if (!(r.kind == kind && r.ref == ref)) out.add(r)
        val a = JSONArray()
        for (r in out.take(MAX)) a.put(JSONObject().put("k", r.kind).put("r", r.ref))
        Prefs.of(ctx).edit().putString(KEY, a.toString()).apply()
    }

    /** A gallery photo as a one-picture design (the same Tile / Preview code shows it). */
    fun galleryDesign(ctx: Context, fileName: String): Design? {
        val f = File(galleryDir(ctx), fileName)
        if (!f.isFile) return null
        return Design("Gallery", f.nameWithoutExtension, f, null, "My photo")
    }

    /** Deletes picked photos that are no longer in Recent (and are not brand new: they may be open in the preview). */
    fun prune(ctx: Context) {
        val keep = list(ctx).filter { it.kind == "g" }.map { it.ref }.toSet()
        val now = System.currentTimeMillis()
        galleryDir(ctx).listFiles()?.forEach {
            if (it.name !in keep && now - it.lastModified() > 60_000L) it.delete()
        }
    }
}

internal object GalleryPick {
    private const val MAX_SIDE = 4096

    /**
     * Blocking: call from a background thread. Decodes the picked photo (EXIF rotation applied, huge photos scaled down)
     * and saves it in the gallery folder. The preview and the Apply step both use this saved copy.
     */
    fun import(ctx: Context, uri: Uri): File? {
        return try {
            val src = ImageDecoder.createSource(ctx.contentResolver, uri)
            val bmp = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE   // the preview reads pixels to pick light / dark glass
                val side = maxOf(info.size.width, info.size.height)
                if (side > MAX_SIDE) dec.setTargetSampleSize(Math.ceil(side / MAX_SIDE.toDouble()).toInt())
            }
            val dir = galleryDir(ctx)
            dir.mkdirs()
            val png = bmp.hasAlpha()
            val f = File(dir, "g_" + System.currentTimeMillis() + if (png) ".png" else ".jpg")
            FileOutputStream(f).use { bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it) }
            bmp.recycle()
            f
        } catch (t: Throwable) {
            Log2.e("gallery import failed", t)
            null
        }
    }

    private fun galleryDir(ctx: Context) = Recents.galleryDir(ctx)
}

package com.thunder.styles

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.thunder.lock.data.source.ClockFaces
import org.json.JSONArray
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Pictures kept in memory, so a screen opens with its own wallpaper already there (no decode on the UI thread,
 * no moment where the phone's current wallpaper shows through first).
 */
internal object Pics {
    private val cache = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.width * value.height * 4
    }
    private val tones = HashMap<String, Float>()
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    /** Width every full screen picture is decoded at, so the screens page and the editor share one bitmap. */
    fun width(c: Context): Int = minOf(c.resources.displayMetrics.widthPixels, 1080)

    fun peek(path: String, w: Int): Bitmap? = cache.get("$path@$w")

    /** Blocking decode (call off the main thread). */
    fun fill(path: String, w: Int): Bitmap? {
        peek(path, w)?.let { return it }
        val b = picture(path, w) ?: return null
        cache.put("$path@$w", b)
        return b
    }

    /** [done] runs on the main thread, at once when the picture is already in memory. */
    fun load(path: String, w: Int, done: (Bitmap?) -> Unit) {
        val hit = peek(path, w)
        if (hit != null) {
            done(hit)
            return
        }
        pool.execute {
            val b = fill(path, w)
            main.post { done(b) }
        }
    }

    /** Brightness (0..1) of the lower part of a picture, where the sheet sits. Null until measured. */
    fun tone(path: String): Float? = tones[path]

    fun measure(path: String, done: (Float) -> Unit) {
        val known = tones[path]
        if (known != null) {
            done(known)
            return
        }
        pool.execute {
            val b = picture(path, 96, soft = true)
            val l = if (b == null) 0f else Luma.of(b).bottom
            main.post {
                tones[path] = l
                done(l)
            }
        }
    }

    /** The phone's current Lock wallpaper (else Home) saved as a file, so a screen can own its picture. */
    fun snapshot(c: Context): String? = try {
        val wm = WallpaperManager.getInstance(c)
        val fd: ParcelFileDescriptor? = wm.getWallpaperFile(WallpaperManager.FLAG_LOCK) ?: wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
        if (fd == null) null else {
            val out = File(c.filesDir, "screens/${System.currentTimeMillis()}.img")
            out.parentFile?.mkdirs()
            ParcelFileDescriptor.AutoCloseInputStream(fd).use { input -> out.outputStream().use { input.copyTo(it) } }
            out.path
        }
    } catch (e: Exception) {
        null
    }

    /** Gets the screens page ready before it is opened: faces parsed, saved wallpapers decoded. */
    fun warm(c: Context) {
        val app = c.applicationContext
        pool.execute { ClockFaces.presets(app) }
        val w = width(app)
        try {
            val a = JSONArray(LockPrefs.string(app, "editor_screens") ?: "[]")
            for (i in 0 until a.length()) {
                val p = a.getJSONObject(i).optString("wall")
                if (p.isNotEmpty()) load(p, w) { }
            }
        } catch (e: JSONException) {
            // nothing saved yet
        }
    }

    /** Deletes pictures in the app's screens folder that no saved screen uses any more (cancelled picks, removed screens). */
    fun prune(c: Context) {
        val app = c.applicationContext
        pool.execute {
            val keep = HashSet<String>()
            keep += LockPrefs.string(app, "editor_wall") ?: ""
            try {
                val a = JSONArray(LockPrefs.string(app, "editor_screens") ?: "[]")
                for (i in 0 until a.length()) keep += a.getJSONObject(i).optString("wall")
            } catch (e: JSONException) {
                return@execute
            }
            File(app.filesDir, "screens").listFiles()?.forEach { if (it.path !in keep) it.delete() }
        }
    }
}

/** Puts a screen's picture on the phone, Home and Lock together. Only the latest request is carried out. */
internal object WallApply {
    private val io = Executors.newSingleThreadExecutor()
    private val latest = AtomicInteger()

    fun to(c: Context, wall: String) {
        if (wall.isEmpty()) return
        val app = c.applicationContext
        if (wall == LockPrefs.string(app, "wall_applied_both")) return
        val mine = latest.incrementAndGet()
        io.execute {
            if (mine != latest.get()) return@execute
            try {
                val b = picture(wall, 1440) ?: return@execute
                if (mine != latest.get()) return@execute
                val both = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                WallpaperManager.getInstance(app).setBitmap(b, null, true, both)
                LockPrefs.putString(app, "wall_applied_both", wall)
            } catch (e: IOException) {
                android.util.Log.w("ThunderStyles", "screen wallpaper", e)
            }
        }
    }
}

/** The screens page hands over to the editor: the editor says when its first frame is up. */
internal object Handover {
    var shown: (() -> Unit)? = null
}

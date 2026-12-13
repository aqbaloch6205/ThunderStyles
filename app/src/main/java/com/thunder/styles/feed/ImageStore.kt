package com.thunder.styles.feed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import com.thunder.lock.data.source.ImageContract
import com.thunder.lock.data.source.RemotePrefsContract
import com.thunder.lock.domain.model.FaceImage
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pictures placed on a clock face. Stored once in the engine's shared folder as `img_<id>.webp` (what the lock screen
 * opens through LockPrefsProvider). Blocking: background thread only.
 */
class ImageStore(private val context: Context) {

    private val dir = RemotePrefsContract.sharedDir(context)

    fun load(id: String): Bitmap? = file(id).takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }

    fun import(uri: String): FaceImage? = try {
        val source = ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_SIDE) {
                val ratio = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                    (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                )
            }
        }
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        dir.mkdirs()
        file(id).outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
        FaceImage(id, bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1))
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun delete(ids: List<String>) = ids.forEach { file(it).delete() }

    /** Removes pictures no face uses any more. */
    fun prune(inUse: Set<String>) {
        dir.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(EXT) }.orEmpty()
            .filter { it.name.removePrefix(PREFIX).removeSuffix(EXT) !in inUse }
            .forEach { it.delete() }
    }

    private fun file(id: String) = File(dir, ImageContract.fileName(id))

    private companion object {
        const val PREFIX = "img_"
        const val EXT = ".webp"
        const val MAX_SIDE = 1024
        const val QUALITY = 92
    }
}

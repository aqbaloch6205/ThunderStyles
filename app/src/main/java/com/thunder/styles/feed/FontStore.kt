package com.thunder.styles.feed

import android.content.Context
import android.graphics.fonts.Font
import android.net.Uri
import android.provider.OpenableColumns
import com.thunder.lock.data.source.FontContract
import com.thunder.lock.data.source.RemotePrefsContract
import com.thunder.lock.domain.model.UserFont
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

/**
 * Fonts the person imports into the editor. The file is stored once, directly in the folder the lock engine reads
 * ([RemotePrefsContract.sharedDir], served by LockPrefsProvider as `font_<id>.ttf`). Blocking: background thread only.
 */
class FontStore(private val context: Context) {

    private val dir = RemotePrefsContract.sharedDir(context)
    private val index = File(context.filesDir, INDEX)

    fun list(): List<UserFont> {
        val labels = names()
        return dir.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(EXT) }.orEmpty()
            .map { f -> f.name.removePrefix(PREFIX).removeSuffix(EXT).let { UserFont(it, labels[it] ?: DEFAULT_NAME) } }
            .sortedBy { it.name.lowercase() }
    }

    fun name(id: String): String? = names()[id]

    fun bytes(id: String): ByteArray? = file(id).takeIf { it.isFile }?.readBytes()

    /** Import from a picker uri. Returns null for anything that is not a TTF/OTF font. */
    fun import(uri: String): UserFont? = try {
        val target = Uri.parse(uri)
        val data = context.contentResolver.openInputStream(target)?.use { it.readBytes() }
        if (data == null || !isFont(data)) null else adopt(data, displayName(target))
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    @Synchronized
    fun adopt(data: ByteArray, name: String): UserFont {
        val id = idOf(data)
        val target = file(id)
        if (!target.isFile) {
            dir.mkdirs()
            target.writeBytes(data)
        }
        val stored = names()
        val label = stored[id] ?: name.ifBlank { DEFAULT_NAME }.also { saveNames(stored + (id to it)) }
        return UserFont(id, label)
    }

    fun delete(id: String) {
        file(id).delete()
        saveNames(names() - id)
    }

    private fun displayName(uri: Uri): String = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: SecurityException) {
        null
    }?.substringBeforeLast('.').orEmpty()

    private fun names(): Map<String, String> = try {
        if (!index.isFile) emptyMap() else JSONObject(index.readText()).let { j -> j.keys().asSequence().associateWith { j.getString(it) } }
    } catch (_: JSONException) {
        emptyMap()
    } catch (_: IOException) {
        emptyMap()
    }

    private fun saveNames(names: Map<String, String>) = index.writeText(JSONObject(names).toString())

    private fun isFont(data: ByteArray): Boolean {
        if (data.size < 12 || data.size > MAX_BYTES) return false
        val tag = ByteBuffer.wrap(data, 0, 4).order(ByteOrder.BIG_ENDIAN).int
        if (tag != 0x00010000 && tag != 0x4F54544F && tag != 0x74727565) return false
        return try {
            Font.Builder(ByteBuffer.allocateDirect(data.size).put(data).also { it.flip() }).build()
            true
        } catch (_: IOException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun idOf(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).take(8).joinToString("") { "%02x".format(it) }

    private fun file(id: String) = File(dir, FontContract.fileName(id))

    private companion object {
        const val INDEX = "font_names.json"
        const val PREFIX = "font_"
        const val EXT = ".ttf"
        const val DEFAULT_NAME = "Custom font"
        const val MAX_BYTES = 24 * 1024 * 1024
    }
}

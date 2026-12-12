package com.thunder.styles

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import com.thunder.lock.data.source.RemotePrefsContract
import com.thunder.lock.data.source.ReportContract
import java.io.File
import java.io.FileNotFoundException

/**
 * Lock screen engine settings for SystemUI (read-only for everyone but this app). SystemUI calls [call] with
 * `read` to get the whole mirror, and opens fonts / images / frames from `files/shared` through [openFile].
 * Protected by STATUS_BAR_SERVICE in the manifest, and the caller package is checked again here.
 */
class LockPrefsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != RemotePrefsContract.METHOD_READ) return super.call(method, arg, extras)
        enforceCaller()
        val context = context ?: return null
        val all = context.getSharedPreferences(RemotePrefsContract.MIRROR, Context.MODE_PRIVATE).all
        val values = Bundle()
        val types = Bundle()
        val removed = ArrayList<String>()
        if (arg == null) {
            all.forEach { (key, value) -> if (key != RemotePrefsContract.COMPLETE_MARKER) put(values, types, key, value) }
        } else if (arg != RemotePrefsContract.COMPLETE_MARKER && !put(values, types, arg, all[arg])) {
            removed += arg
        }
        return Bundle().apply {
            putBundle(RemotePrefsContract.VALUES, values)
            putBundle(RemotePrefsContract.TYPES, types)
            putStringArrayList(RemotePrefsContract.REMOVED, removed)
            putBoolean(RemotePrefsContract.COMPLETE, all[RemotePrefsContract.COMPLETE_MARKER] == true)
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        enforceCaller()
        if (mode != "r") throw SecurityException("Read only")
        val context = context ?: throw FileNotFoundException(uri.toString())
        val segments = uri.pathSegments
        if (segments.size != 2 || segments[0] != RemotePrefsContract.FILES) throw FileNotFoundException(uri.toString())
        val dir = RemotePrefsContract.sharedDir(context).canonicalFile
        val file = File(dir, segments[1]).canonicalFile
        if (file.parentFile != dir || !file.isFile) throw FileNotFoundException(segments[1])
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun enforceCaller() {
        if (Binder.getCallingUid() == Process.myUid()) return
        if (callingPackage == ReportContract.SYSTEMUI_PACKAGE) return
        throw SecurityException("Caller not allowed")
    }

    private fun put(values: Bundle, types: Bundle, key: String, value: Any?): Boolean {
        val type = when (value) {
            is Boolean -> RemotePrefsContract.TYPE_BOOLEAN.also { values.putBoolean(key, value) }
            is Int -> RemotePrefsContract.TYPE_INT.also { values.putInt(key, value) }
            is Long -> RemotePrefsContract.TYPE_LONG.also { values.putLong(key, value) }
            is Float -> RemotePrefsContract.TYPE_FLOAT.also { values.putFloat(key, value) }
            is String -> RemotePrefsContract.TYPE_STRING.also { values.putString(key, value) }
            is Set<*> -> RemotePrefsContract.TYPE_STRING_SET.also { values.putStringArray(key, value.filterIsInstance<String>().toTypedArray()) }
            else -> return false
        }
        types.putString(key, type)
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

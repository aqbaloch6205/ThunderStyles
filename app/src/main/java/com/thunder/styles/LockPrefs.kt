package com.thunder.styles

import android.content.Context
import android.content.SharedPreferences
import com.thunder.lock.data.source.RemotePrefsContract

/**
 * Settings of the lock screen engine. Written to the mirror that [LockPrefsProvider] serves; every change also pings
 * SystemUI (it observes the `changed` uri) so the lock screen follows live.
 */
internal object LockPrefs {

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(RemotePrefsContract.MIRROR, Context.MODE_PRIVATE)

    /** Marks the mirror as complete: absent keys then mean "default" instead of "not loaded yet". */
    fun init(c: Context) {
        val p = sp(c)
        if (p.getBoolean(RemotePrefsContract.COMPLETE_MARKER, false)) return
        p.edit().putBoolean(RemotePrefsContract.COMPLETE_MARKER, true).apply()
        notify(c, null)
    }

    fun int(c: Context, key: String, def: Int): Int = sp(c).getInt(key, def)
    fun bool(c: Context, key: String, def: Boolean): Boolean = sp(c).getBoolean(key, def)
    fun string(c: Context, key: String): String? = sp(c).getString(key, null)

    fun putInt(c: Context, key: String, v: Int) = edit(c, key) { putInt(key, v) }
    fun putBool(c: Context, key: String, v: Boolean) = edit(c, key) { putBoolean(key, v) }
    fun putString(c: Context, key: String, v: String) = edit(c, key) { putString(key, v) }
    fun remove(c: Context, key: String) = edit(c, key) { remove(key) }

    private fun edit(c: Context, key: String, block: SharedPreferences.Editor.() -> Unit) {
        sp(c).edit().apply(block).putBoolean(RemotePrefsContract.COMPLETE_MARKER, true).apply()
        notify(c, key)
    }

    private fun notify(c: Context, key: String?) {
        try {
            c.applicationContext.contentResolver.notifyChange(RemotePrefsContract.changedUri(key), null)
        } catch (_: Throwable) {
        }
    }
}

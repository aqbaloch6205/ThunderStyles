package com.thunder.styles

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/** Talks to Thunder Lock Styles (the clock editor, and the settings the lock screen engine reads). */
internal object LockStylesBridge {
    private const val PACKAGE = "com.thunder.lockstyles"
    private val URI = Uri.parse("content://$PACKAGE.screens")

    fun editor(): Intent = Intent("$PACKAGE.action.EDIT").setPackage(PACKAGE)

    fun export(c: Context): String? = try {
        c.contentResolver.call(URI, "export", null, null)?.getString("screen")
    } catch (e: Exception) {
        Log.w("ThunderStyles", "Lock Styles export failed", e)
        null
    }

    fun apply(c: Context, screen: String) {
        try {
            c.contentResolver.call(URI, "apply", screen, null)
        } catch (e: Exception) {
            Log.w("ThunderStyles", "Lock Styles apply failed", e)
        }
    }
}

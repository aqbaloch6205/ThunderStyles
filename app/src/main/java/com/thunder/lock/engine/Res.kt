package com.thunder.lock.engine

import android.content.res.Resources
import com.thunder.lock.BuildConfig

/**
 * Resources come from the Styles app (SystemUI has no resources of its own for this engine), so they are looked up
 * by name instead of by generated R ids. The Styles app must ship them with exactly these names.
 */
internal fun Resources.resId(type: String, name: String): Int = getIdentifier(name, type, BuildConfig.APPLICATION_ID)

internal fun Resources.str(name: String): String {
    val id = resId("string", name)
    return if (id != 0) getString(id) else name
}

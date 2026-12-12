package com.thunder.lock.engine

import android.graphics.Bitmap
import java.util.concurrent.CopyOnWriteArraySet

object AppWidgetSnapshots {

    private var loader: ((String, String, Int, Int) -> Bitmap?)? = null
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    fun init(loader: (String, String, Int, Int) -> Bitmap?) {
        this.loader = loader
    }

    fun get(slot: String, provider: String, widthDp: Int, heightDp: Int): Bitmap? = try {
        loader?.invoke(slot, provider, widthDp, heightDp)
    } catch (_: Throwable) {
        null
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged() {
        listeners.forEach { it() }
    }
}

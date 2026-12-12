package com.thunder.lock.engine

import android.util.Log
import java.io.File

/**
 * The bundled fonts are not app resources: they ship with the ROM in [DIR]. Files are matched by name, ignoring case,
 * punctuation, a leading "font" and any suffix such as "-VariableFont" or "[wght]" (shortest match wins).
 */
object ThunderFonts {

    const val DIR = "/system/product/fonts/ThunderClock"
    private const val TAG = "ThunderLock"

    private val index: Map<String, File> by lazy {
        File(DIR).listFiles { file -> file.isFile && file.extension.lowercase() in EXTENSIONS }
            .orEmpty()
            .associateBy { norm(it.nameWithoutExtension) }
    }

    private val resolved = HashMap<String, File?>()

    fun norm(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }.removePrefix("font")

    fun find(name: String): File? = synchronized(resolved) {
        resolved.getOrPut(name) {
            val key = norm(name)
            val found = index[key] ?: index.entries
                .filter { it.key.startsWith(key) || key.startsWith(it.key) }
                .minByOrNull { it.key.length }?.value
            if (found == null) Log.w(TAG, "Bundled font \"$name\" not found in $DIR (${index.size} files)")
            found
        }
    }

    /** The default clock font (Roboto Flex variable). */
    fun flex(): File? = find("morph_roboto_flex") ?: find("roboto_flex")

    fun names(): List<String> = index.values.map { it.name }.sorted()

    private val EXTENSIONS = setOf("ttf", "otf")
}

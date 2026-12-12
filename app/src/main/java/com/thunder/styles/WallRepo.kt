package com.thunder.styles

import java.io.File

/** One wallpaper design = a Light and a Dark picture. */
internal data class Design(
    val category: String,
    val name: String,
    val light: File?,
    val dark: File?,
    /** Shown instead of the folder name (used for the user's own gallery photos). */
    val label: String? = null
) {
    val id: String get() = "$category/$name"
    val title: String
        get() = label ?: name.replace('_', ' ').replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
    val categoryTitle: String get() = category.replace('_', ' ')

    /** The picture for the theme; falls back to the other one if a variant is missing. */
    fun file(night: Boolean): File? = (if (night) dark else light) ?: dark ?: light
}

internal object WallRepo {
    /** Where the ROM ships them. */
    const val ROM_ROOT = "/product/media/ThunderWallpapers"

    /** Quick test without flashing: adb push the folder here (readable by the app without any permission). */
    const val DEV_ROOT = "/storage/emulated/0/Android/media/com.thunder.styles/ThunderWallpapers"

    private val order: Map<String, List<String>> = linkedMapOf(
        "Signature" to listOf("Orbit", "Prism", "Capsule"),
        "Aviation" to listOf("JF17", "JF17_Formation"),
        "Abstract" to listOf("Flow", "Dunes", "Contour"),
        "Trend_2027" to listOf("LiquidGlass", "Expressive", "DotMatrix", "Aura"),
        "Gaming" to listOf("HUD", "DropZone", "Airdrop"),
        "Dialogues" to listOf("Lag", "Ekgame", "Ping", "Noob", "Chappal", "Battery")
    )

    private val exts = setOf("webp", "jpg", "jpeg", "png")

    private fun File.isPicture(): Boolean = isFile && extension.lowercase() in exts

    fun load(): List<Design> {
        val out = LinkedHashMap<String, Design>()
        for (root in listOf(ROM_ROOT, DEV_ROOT)) {
            val cats = File(root).listFiles { f -> f.isDirectory && !f.name.equals("Preview", true) } ?: continue
            for (c in cats) {
                val names = c.listFiles { f -> f.isDirectory } ?: continue
                for (n in names) {
                    val files = n.listFiles() ?: continue
                    val light = files.firstOrNull { it.isPicture() && it.nameWithoutExtension.endsWith("_Light", true) }
                    val dark = files.firstOrNull { it.isPicture() && it.nameWithoutExtension.endsWith("_Dark", true) }
                    if (light == null && dark == null) continue
                    val d = Design(c.name, n.name, light, dark)
                    if (!out.containsKey(d.id)) out[d.id] = d
                }
            }
        }
        val catRank = order.keys.toList()
        return out.values.sortedWith(
            compareBy<Design>(
                { catRank.indexOf(it.category).let { i -> if (i < 0) Int.MAX_VALUE else i } },
                { it.category },
                { order[it.category]?.indexOf(it.name)?.let { i -> if (i < 0) Int.MAX_VALUE else i } ?: Int.MAX_VALUE },
                { it.name }
            )
        )
    }
}

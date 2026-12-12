package com.thunder.lock.engine


object BundledFonts {

    const val SCHEME = "res:"

    /** Name -> resource-style name. The files live in [ThunderFonts.DIR] (ROM), matched by name, not as app resources. */

    val ids: Map<String, String> = mapOf(
        "inter" to "font_inter",
        "google_sans_flex" to "font_google_sans_flex",
        "manrope" to "font_manrope",
        "jetbrains_mono" to "font_jetbrains_mono",
        "fraunces" to "font_fraunces",
        "space_grotesk" to "font_space_grotesk",
        "oswald" to "font_oswald",
        "unbounded" to "font_unbounded",
        "doto" to "font_doto",
        "playfair" to "font_playfair",
        "rubik" to "font_rubik",
        "archivo" to "font_archivo",
        "big_shoulders" to "font_big_shoulders",
        "orbitron" to "font_orbitron",
        "sora" to "font_sora",
        "outfit" to "font_outfit",
        "lexend" to "font_lexend",
        "quicksand" to "font_quicksand",
        "nunito" to "font_nunito",
        "montserrat" to "font_montserrat",
        "plus_jakarta" to "font_plus_jakarta",
        "urbanist" to "font_urbanist",
        "figtree" to "font_figtree",
        "bebas" to "font_bebas",
        "anton" to "font_anton",
        "bodoni" to "font_bodoni",
        "instrument_serif" to "font_instrument_serif",
        "dm_serif" to "font_dm_serif",
        "caveat" to "font_caveat",
        "share_tech_mono" to "font_share_tech_mono",
        "monoton" to "font_monoton",
        "michroma" to "font_michroma",
        "major_mono" to "font_major_mono",
        "dynapuff" to "font_dynapuff",
        "bagel_fat" to "font_bagel_fat",
        "fredoka" to "font_fredoka",
        "abril" to "font_abril",
        "shrikhand" to "font_shrikhand",
        "gloock" to "font_gloock",
        "caveat_brush" to "font_caveat_brush",
        "londrina" to "font_londrina",
        "gochi" to "font_gochi",
        "mansalva" to "font_mansalva",
        "sedgwick" to "font_sedgwick",
        "doodle" to "font_doodle",
        "symbols" to "font_symbols"
    )

    val widthAxis: Set<String> = setOf("google_sans_flex", "archivo", "dynapuff", "fredoka")
}

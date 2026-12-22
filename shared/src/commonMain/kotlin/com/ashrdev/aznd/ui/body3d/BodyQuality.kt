package com.ashrdev.aznd.ui.body3d

/**
 * Level of detail of the 3D body: [lod] is the number of the bundled file (see [fileOf]). [subdivided] builds the level at load time by
 * subdividing that file once (Ultra), which gives growth and shrink more vertices to spread over.
 */
enum class BodyQuality(val lod: Int, val label: String, val subdivided: Boolean = false) {
    LOW(0, "Low"),
    MEDIUM(1, "Medium"),
    HIGH(2, "High"),
    ULTRA(2, "Ultra", subdivided = true);

    /** The lod file whose normal map this level uses (the full-source High level has none), or null. */
    val mapLod: Int?
        get() = when (this) {
            LOW -> 0
            MEDIUM -> 1
            HIGH -> null
            ULTRA -> null
        }

    /** The next cheaper level, used while the body is being dragged; null for the cheapest. */
    val lower: BodyQuality?
        get() = when (this) {
            ULTRA -> HIGH
            HIGH -> MEDIUM
            MEDIUM -> LOW
            LOW -> null
        }

    companion object {
        /** Name of the bundled file of level [lod], without its extension. */
        fun fileOf(lod: Int): String = when (lod) {
            0 -> "body_low"
            1 -> "body_medium"
            else -> "body_high"
        }

        fun ofLod(lod: Int): BodyQuality = entries.firstOrNull { it.lod == lod && !it.subdivided } ?: MEDIUM

        /**
         * The level a stored setting of settings version 1 stands for now: the files were renumbered when the smallest level was dropped, so the
         * old Medium, High and Ultra geometry is now Low, Medium and High.
         */
        fun fromLegacy(stored: BodyQuality): BodyQuality = when (stored) {
            LOW, MEDIUM -> LOW
            HIGH -> MEDIUM
            ULTRA -> HIGH
        }
    }
}

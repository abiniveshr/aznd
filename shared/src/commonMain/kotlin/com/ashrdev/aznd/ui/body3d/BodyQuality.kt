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

    /** The lod file whose normal map this level uses, or null. No level has one now: the surfaces carry their detail themselves. */
    val mapLod: Int? get() = null

    /** The next cheaper level, used while the body is being dragged; null for the cheapest. */
    val lower: BodyQuality?
        get() = when (this) {
            ULTRA -> HIGH
            HIGH -> MEDIUM
            MEDIUM -> LOW
            LOW -> null
        }

    companion object {
        /** The level below Low that every shape is solved on and that carries the shown one along while it changes: a third of Low's vertices. Nobody can choose it. */
        const val DRAFT = -1

        /** Name of the bundled file of level [lod], without its extension. */
        fun fileOf(lod: Int): String = when (lod) {
            DRAFT -> "body_draft"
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

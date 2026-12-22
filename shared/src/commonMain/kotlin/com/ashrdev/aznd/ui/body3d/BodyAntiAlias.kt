package com.ashrdev.aznd.ui.body3d

/**
 * Smoothing of the body: [OFF], or [FULL] ("On"): 4x multisampling on the GPU, and on the software fallback supersampling at twice the size while the model is not moved.
 * The enum names are the stored values; FULL is what the older "When still" setting was saved as.
 */
enum class BodyAntiAlias(val label: String) {
    OFF("Off"),
    FULL("On")
}

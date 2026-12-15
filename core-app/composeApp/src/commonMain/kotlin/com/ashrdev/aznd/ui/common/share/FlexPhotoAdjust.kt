package com.ashrdev.aznd.ui.common.share

import kotlin.math.abs

/**
 * How a picture is adjusted before it is drawn: the light, the colour and the effects of a photo card, and of the poster's
 * background photo. Every number is neutral at its default, so an untouched picture is drawn exactly as it is (and saves nothing).
 *
 * Light and colour run from -1 (least) to 1 (most), 0 is as shot; [fade] and [grain] run from 0 to 1. The vignette's [vignette] runs from -1
 * (darkens the edges) to 1 (lightens them); its other numbers only matter while it is on.
 */
data class FlexPhotoAdjust(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    /** -1 cooler (blue) to 1 warmer (orange). */
    val warmth: Float = 0f,
    /** -1 greener to 1 more magenta. */
    val tint: Float = 0f,
    /** Lifts the blacks to a soft grey and pulls the colour back a little: the faded print look. */
    val fade: Float = 0f,
    /** Brings the bright parts down (-) or up (+). */
    val highlights: Float = 0f,
    /** Brings the dark parts up (+) or down (-). */
    val shadows: Float = 0f,
    /** Film grain: how strong it is (0 off), how coarse each speck is and how rough (0 soft and cloudy, 1 sharp and gritty). */
    val grain: Float = 0f,
    val grainSize: Float = 0.35f,
    val grainRough: Float = 0.5f,
    /** The vignette: -1 darkens the edges, 1 lightens them, 0 off. */
    val vignette: Float = 0f,
    /** How far the clear middle reaches (0 small, 1 almost to the edges). */
    val vignetteSize: Float = 0.5f,
    /** -1 follows a long frame more tightly, 0 follows the frame, 1 a circle. */
    val vignetteRound: Float = 0f,
    /** How softly it fades (0 a clear edge, 1 very soft). */
    val vignetteFeather: Float = 0.5f,
    /** How much the brightest parts keep their light under a dark vignette (or their dark under a light one). */
    val vignetteProtect: Float = 0f,
    /** The look this started from ([FlexPhotoLooks] key), "" when none; [filterAmount] is how much of it was applied. */
    val filter: String = "",
    val filterAmount: Float = 1f
) {
    /** True when the picture is drawn as it is: nothing adjusted (the look's name alone changes nothing). */
    val isNeutral: Boolean
        get() = !hasColour && !hasTone && !hasGrain && !hasVignette

    /** The colour numbers (a colour matrix does them). */
    val hasColour: Boolean
        get() = brightness != 0f || contrast != 0f || saturation != 0f || warmth != 0f || tint != 0f || fade != 0f

    /** Highlights or shadows (they need the pixels, see [FlexPhotoFx]). */
    val hasTone: Boolean get() = highlights != 0f || shadows != 0f

    val hasGrain: Boolean get() = grain > 0.001f

    val hasVignette: Boolean get() = abs(vignette) > 0.001f

    /** Only what changes the picture's pixels, for caching the adjusted picture (the vignette and the grain are drawn over it). */
    internal fun pixels(): FlexPhotoAdjust = FlexPhotoAdjust(
        brightness, contrast, saturation, warmth, tint, fade, highlights, shadows
    )
}

/** A named look: the numbers it sets (its own [filter] key included by [FlexPhotoLooks.apply]). */
class FlexPhotoLook(val key: String, val label: String, val values: FlexPhotoAdjust)

/** The looks a photo can start from; picking one sets every number (see [apply]), the person then adjusts from there. */
object FlexPhotoLooks {
    val none = FlexPhotoLook("", "None", FlexPhotoAdjust())

    val all: List<FlexPhotoLook> = listOf(
        none,
        FlexPhotoLook("vivid", "Vivid", FlexPhotoAdjust(contrast = 0.12f, saturation = 0.35f, shadows = 0.08f)),
        FlexPhotoLook("warm", "Warm", FlexPhotoAdjust(warmth = 0.4f, tint = 0.05f, saturation = 0.08f, brightness = 0.03f)),
        FlexPhotoLook("cool", "Cool", FlexPhotoAdjust(warmth = -0.4f, tint = -0.04f, contrast = 0.05f)),
        FlexPhotoLook("fade", "Fade", FlexPhotoAdjust(fade = 0.45f, saturation = -0.15f, contrast = -0.08f)),
        FlexPhotoLook(
            "film", "Film",
            FlexPhotoAdjust(
                fade = 0.25f, warmth = 0.15f, saturation = -0.1f, contrast = 0.06f, grain = 0.4f, grainSize = 0.4f, grainRough = 0.55f,
                vignette = -0.35f, vignetteSize = 0.5f, vignetteFeather = 0.7f
            )
        ),
        FlexPhotoLook("mono", "Mono", FlexPhotoAdjust(saturation = -1f, contrast = 0.05f)),
        FlexPhotoLook(
            "noir", "Noir",
            FlexPhotoAdjust(
                saturation = -1f, contrast = 0.4f, shadows = -0.15f, vignette = -0.55f, vignetteSize = 0.4f, vignetteFeather = 0.6f,
                vignetteProtect = 0.2f
            )
        ),
        FlexPhotoLook("matte", "Matte", FlexPhotoAdjust(fade = 0.5f, contrast = -0.05f, saturation = -0.2f, highlights = -0.15f, shadows = 0.15f)),
        FlexPhotoLook("punch", "Punch", FlexPhotoAdjust(contrast = 0.3f, saturation = 0.4f, highlights = -0.15f, shadows = 0.2f))
    )

    fun byKey(key: String): FlexPhotoLook? = all.firstOrNull { it.key == key }

    /**
     * [look] applied at [amount] (0 none, 1 whole): every number moved that fraction of the way from neutral to the look's. The
     * vignette's shape numbers (size, feather ...) are the look's as soon as it is on. The result remembers the look and the amount.
     */
    fun apply(look: FlexPhotoLook, amount: Float = 1f): FlexPhotoAdjust {
        val t = amount.coerceIn(0f, 1f)
        if (look.key.isEmpty()) return FlexPhotoAdjust()
        val v = look.values
        return FlexPhotoAdjust(
            brightness = v.brightness * t, contrast = v.contrast * t, saturation = v.saturation * t,
            warmth = v.warmth * t, tint = v.tint * t, fade = v.fade * t, highlights = v.highlights * t, shadows = v.shadows * t,
            grain = v.grain * t, grainSize = v.grainSize, grainRough = v.grainRough,
            vignette = v.vignette * t, vignetteSize = v.vignetteSize, vignetteRound = v.vignetteRound,
            vignetteFeather = v.vignetteFeather, vignetteProtect = v.vignetteProtect,
            filter = look.key, filterAmount = t
        )
    }
}

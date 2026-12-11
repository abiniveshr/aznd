package com.ashrdev.aznd.ui.theme

import com.ashrdev.aznd.ui.decor.decorated
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where an inner card's colour comes from. */
enum class InnerCardColorMode(val label: String) {
    /** A wash of the card's text colour: shows on any card, light or dark, plain or patterned. */
    TINT("Text-colour tint"),

    /** Its own colour, gradient and patterns, like the regular cards. */
    OWN("Own colour")
}

/**
 * How an inner card's colour layer mixes with the card beneath it. Add / Screen / Lighten brighten, Multiply / Darken
 * darken, Difference / Exclusion subtract. Modes past [MULTIPLY] need Android 10; older phones draw them as Normal.
 */
enum class InnerCardBlend(val label: String, val mode: BlendMode, val needsQ: Boolean) {
    NORMAL("Normal", BlendMode.SrcOver, false),
    ADD("Add", BlendMode.Plus, false),
    SCREEN("Screen", BlendMode.Screen, false),
    MULTIPLY("Multiply", BlendMode.Multiply, false),
    OVERLAY("Overlay", BlendMode.Overlay, true),
    SOFT_LIGHT("Soft light", BlendMode.Softlight, true),
    LIGHTEN("Lighten", BlendMode.Lighten, true),
    DARKEN("Darken", BlendMode.Darken, true),
    DIFFERENCE("Difference (subtract)", BlendMode.Difference, true),
    EXCLUSION("Exclusion", BlendMode.Exclusion, true)
}

/**
 * The look of cards that sit inside other cards (the running workout's set tiles): the regular card settings
 * (colour / gradient / patterns, corner, border) plus overlay settings. The layers, bottom to top:
 *  1. [blurDp]: the outer card's own fill drawn again, blurred: a frosted look over a patterned or gradient card
 *     (a plain card looks the same). Android 12+ only.
 *  2. The colour layer ([colorMode]): a text-colour tint, or its own colour and fill, at [opacity], mixed in with
 *     [blend]. A special card (e.g. the open set) adds [activeBoost] ("Special extra") to its opacity.
 *  3. [brightness] -1..1: a white (lighter) or black (darker) veil on top.
 *  4. [borderDp] in the outline colour; [cornerDp] < 0 = automatic (the outer card's corner less its padding).
 * The defaults are the look the set tiles had before this setting existed.
 */
data class InnerCardStyle(
    val colorMode: InnerCardColorMode = InnerCardColorMode.TINT,
    val color: Int = 0xFF808080.toInt(),
    val fill: FillStyle = FillStyle.Plain,
    val opacity: Float = 0.05f,
    val activeBoost: Float = 0.04f,
    val brightness: Float = 0f,
    val blurDp: Float = 0f,
    val blend: InnerCardBlend = InnerCardBlend.NORMAL,
    val cornerDp: Int = AUTO_CORNER,
    val borderDp: Float = 0f
) {
    companion object {
        const val AUTO_CORNER = -1
        const val MAX_BLUR_DP = 24f
    }
}

fun InnerCardStyle.toJson(): JSONObject = JSONObject().apply {
    put("colorMode", colorMode.name)
    put("color", color)
    if (!fill.isPlain) put("fill", fill.toJson())
    put("opacity", opacity.toDouble())
    put("activeBoost", activeBoost.toDouble())
    put("brightness", brightness.toDouble())
    put("blurDp", blurDp.toDouble())
    put("blend", blend.name)
    put("cornerDp", cornerDp)
    put("borderDp", borderDp.toDouble())
}

fun innerCardFromJson(o: JSONObject?): InnerCardStyle {
    val d = InnerCardStyle()
    if (o == null) return d
    return InnerCardStyle(
        colorMode = InnerCardColorMode.entries.firstOrNull { it.name == o.optString("colorMode") } ?: d.colorMode,
        color = o.optInt("color", d.color),
        fill = o.optJSONObject("fill")?.let { fillStyleFromJson(it) } ?: FillStyle.Plain,
        opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat().coerceIn(0f, 1f),
        activeBoost = o.optDouble("activeBoost", d.activeBoost.toDouble()).toFloat().coerceIn(0f, 1f),
        brightness = o.optDouble("brightness", d.brightness.toDouble()).toFloat().coerceIn(-1f, 1f),
        blurDp = o.optDouble("blurDp", d.blurDp.toDouble()).toFloat().coerceIn(0f, InnerCardStyle.MAX_BLUR_DP),
        blend = InnerCardBlend.entries.firstOrNull { it.name == o.optString("blend") } ?: d.blend,
        cornerDp = o.optInt("cornerDp", d.cornerDp).coerceIn(InnerCardStyle.AUTO_CORNER, 32),
        borderDp = o.optDouble("borderDp", d.borderDp.toDouble()).toFloat().coerceIn(0f, MAX_BORDER_DP)
    )
}

/**
 * The corner of an inner card inside a card of [outerCorner] dp with [padding] dp padding: the set corner, or
 * automatically the outer corner less the padding but never under a third of it, on the 4 dp grid, at least 4 dp.
 */
fun InnerCardStyle.cornerFor(outerCorner: Int, padding: Float = 16f): Dp {
    if (cornerDp >= 0) return cornerDp.dp
    val c = outerCorner.toFloat()
    val r = maxOf(c - padding, c * 0.33f)
    return ((r / 4f).roundToInt() * 4).coerceAtLeast(4).dp
}

/**
 * An inner card: the [style]'s layers (see [InnerCardStyle]) behind [content]. [open] marks the card in focus (the
 * open set): it is stronger by [InnerCardStyle.activeBoost]. [style] defaults to the current theme's.
 */
@Composable
fun InnerCard(
    open: Boolean,
    modifier: Modifier = Modifier,
    style: InnerCardStyle = LocalAzndStyle.current.innerCard,
    shape: Shape = RoundedCornerShape(style.cornerFor(LocalAzndStyle.current.cardCorner)),
    content: @Composable BoxScope.() -> Unit
) {
    val az = LocalAzndStyle.current
    val alpha by animateFloatAsState(
        (style.opacity + if (open) style.activeBoost else 0f).coerceIn(0f, 1f),
        tween(220),
        label = "innerAlpha"
    )
    val blendOk = !style.blend.needsQ || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val blend = if (blendOk) style.blend.mode else BlendMode.SrcOver
    val canBlur = style.blurDp > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(
        modifier = modifier
            .decorated(com.ashrdev.aznd.ui.decor.DecorTypes.INNER)
            .clip(shape)
            .then(if (style.borderDp > 0f) Modifier.border(style.borderDp.dp, az.shapes[ShapeElement.INNER]?.borderColor?.let { androidx.compose.ui.graphics.Color(it) } ?: az.outline, shape) else Modifier)
    ) {
        // 1. Frosted: the outer card's fill again, blurred.
        if (canBlur) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val r = style.blurDp.dp.toPx()
                        renderEffect = BlurEffect(r, r, TileMode.Clamp)
                        clip = true
                        this.shape = shape
                    }
                    .azndFill(az.fill(ThemeColor.CARD), shape)
            )
        }
        // 2. The colour layer, at its opacity, mixed in with its blend mode.
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    this.alpha = alpha
                    blendMode = blend
                    // Its own layer, so the opacity applies to the whole fill (pattern included) at once.
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .then(
                    when (style.colorMode) {
                        InnerCardColorMode.TINT -> Modifier.background(LocalContentColor.current, shape)
                        InnerCardColorMode.OWN -> Modifier.azndFill(ResolvedFill(Color(style.color), style.fill), shape)
                    }
                )
        )
        // 3. Brightness: a white or black veil.
        if (style.brightness != 0f) {
            val veil = if (style.brightness > 0f) Color.White else Color.Black
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(veil.copy(alpha = abs(style.brightness) * 0.6f), shape)
            )
        }
        // Extra room so content clears a strongly rounded corner (0 at ordinary radii): see cornerExtraPad.
        // The theme's own extra padding and text size for inner cards (the shared per-element overrides).
        val ov = az.shapes[ShapeElement.INNER]
        val extra = cornerExtraPad(style.cornerFor(az.cardCorner), basePad = 12.dp, maxPad = 24.dp) + (ov?.padding?.dp ?: 0.dp)
        val scale = ov?.textScale
        val body: @Composable () -> Unit = { if (extra > 0.dp) Box(Modifier.padding(extra)) { content() } else content() }
        if (scale != null && scale != 1f) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * scale)
            ) { body() }
        } else body()
    }
}

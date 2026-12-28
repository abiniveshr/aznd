package com.ashrdev.aznd.ui.body3d.gpu

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.ui.body3d.BodyAsset
import com.ashrdev.aznd.ui.body3d.BodyParts
import com.ashrdev.aznd.ui.body3d.BodyRenderMode
import com.ashrdev.aznd.ui.body3d.BodyStyle
import com.ashrdev.aznd.ui.body3d.PartStyle
import com.ashrdev.aznd.ui.body3d.group
import kotlin.math.max
import kotlin.math.pow

/** What the surface of a part is drawn with. */
internal object Fill {
    const val NONE = 0
    const val LIT = 1
    const val FADE = 2
    const val FIBRE = 3
    const val DEPTH = 4
}

/**
 * A [BodyStyle] worked out per part of one asset, in the terms of the materials: which material the surface takes
 * and its parameters, and whether the part also has an edge outline. Colours are linear.
 */
internal class GpuStyle(count: Int, val dark: Boolean) {
    /** Nothing on the surfaces: no fibres, and the light runs smoothly over them. */
    var plain = false

    val fill = IntArray(count)
    val base = FloatArray(count * 3)
    val alpha = FloatArray(count)
    val holo = FloatArray(count)
    val rim = FloatArray(count * 3)
    val stripe = FloatArray(count * 3)
    val strength = FloatArray(count)
    val line = BooleanArray(count)
    val lineColor = FloatArray(count * 3)
    val lineAlpha = FloatArray(count)

    /** Whether a tap can land on the part. */
    fun pickable(part: Int): Boolean = fill[part] != Fill.NONE && fill[part] != Fill.DEPTH && alpha[part] >= PICK_MIN_ALPHA

    private fun put(target: FloatArray, part: Int, c: Color) {
        target[part * 3] = linear(c.red)
        target[part * 3 + 1] = linear(c.green)
        target[part * 3 + 2] = linear(c.blue)
    }

    internal fun setBase(part: Int, c: Color) = put(base, part, c)
    internal fun setRim(part: Int, c: Color) = put(rim, part, c)
    internal fun setStripe(part: Int, c: Color) = put(stripe, part, c)
    internal fun setLine(part: Int, c: Color, a: Float) {
        line[part] = true
        put(lineColor, part, c)
        lineAlpha[part] = a.coerceIn(0f, 1f)
    }

    companion object {
        const val GHOST_ALPHA = 0.10f
        const val GHOST_ALPHA_LIGHT = 0.2f
        const val PICK_MIN_ALPHA = 0.15f
        private const val BONE_STRENGTH = 0.5f
        private const val DEEP_STRENGTH = 0.42f
        private const val BACKGROUND_STRENGTH = 0.4f
        private const val PLAIN_STRENGTH = 0.9f
        private const val HOLO_BASE_ALPHA = 0.15f

        fun linear(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

        fun resolve(asset: BodyAsset, style: BodyStyle, mode: BodyRenderMode): GpuStyle {
            val out = GpuStyle(asset.parts.size, style.dark)
            out.plain = mode == BodyRenderMode.SOLID
            when (mode) {
                BodyRenderMode.FIBRE_LINES, BodyRenderMode.HOLOGRAM -> resolveLinework(asset, style, mode, out)
                else -> resolveSurface(asset, style, mode, out)
            }
            return out
        }

        private fun resolveSurface(asset: BodyAsset, style: BodyStyle, mode: BodyRenderMode, out: GpuStyle) {
            for ((i, part) in asset.parts.withIndex()) {
                val info = part.info
                if ((info.isBone || info.withBones) && !style.showBones) continue
                val byPart = style.byPart[info.name] ?: style.byPart[BodyParts.baseName(info.name)]
                val styled: PartStyle?
                val ps: PartStyle
                if (info.isBone) {
                    styled = byPart ?: style.bone
                    ps = styled
                } else {
                    styled = byPart ?: info.muscle?.let { style.byMuscle[it] } ?: info.group?.let { style.byGroup[it] }
                    ps = styled ?: style.muscleBase
                }
                if (!ps.visible) continue
                var a = ps.alpha * ps.color.alpha
                val wire = ps.wireframe
                val fills: Boolean
                val lines: Boolean
                when (mode) {
                    BodyRenderMode.XRAY -> {
                        if (styled == null) a = if (style.dark) GHOST_ALPHA else GHOST_ALPHA_LIGHT
                        fills = !wire
                        lines = wire
                    }
                    BodyRenderMode.WIREFRAME -> {
                        fills = styled != null && !wire
                        lines = true
                    }
                    else -> {
                        fills = !wire
                        lines = wire
                    }
                }
                a = a.coerceIn(0f, 1f)
                out.alpha[i] = a
                val ghost = mode == BodyRenderMode.XRAY && styled == null && !style.dark
                out.setBase(i, if (ghost) lerp(Color.Black, ps.color, 0.55f) else ps.color)
                out.fill[i] = when {
                    fills -> if (a >= 0.999f) Fill.LIT else Fill.FADE
                    lines -> Fill.DEPTH
                    else -> Fill.NONE
                }
                if (lines) {
                    val ea = if (mode == BodyRenderMode.WIREFRAME) {
                        if (styled == null) 0.55f else max(a, 0.6f)
                    } else a
                    val lineColor = if (fills) lerp(Color.Black, ps.color, 0.55f) else ps.color
                    out.setLine(i, lineColor.copy(alpha = 1f), ea)
                }
            }
        }

        private fun resolveLinework(asset: BodyAsset, style: BodyStyle, mode: BodyRenderMode, out: GpuStyle) {
            val styledCount = style.byMuscle.size + style.byGroup.size + style.byPart.size
            val selective = styledCount in 1 until Muscle.values().size
            for ((i, part) in asset.parts.withIndex()) {
                val info = part.info
                if ((info.isBone || info.withBones) && !style.showBones) continue
                val byPart = style.byPart[info.name] ?: style.byPart[BodyParts.baseName(info.name)]
                val color: Color
                val s: Float
                if (info.isBone) {
                    val ps = byPart ?: style.bone
                    if (!ps.visible) continue
                    color = ps.color
                    s = BONE_STRENGTH * ps.alpha
                } else {
                    val styled = byPart ?: info.muscle?.let { style.byMuscle[it] } ?: info.group?.let { style.byGroup[it] }
                    if (styled != null) {
                        if (!styled.visible) continue
                        color = styled.color
                        s = styled.alpha * styled.color.alpha
                    } else {
                        val tint = info.tint?.let { style.groupTint[it] } ?: style.deepTint
                        color = if (tint == Color.Unspecified) style.muscleBase.color else tint
                        s = when {
                            info.muscle == null -> DEEP_STRENGTH
                            styledCount > 0 -> BACKGROUND_STRENGTH
                            else -> PLAIN_STRENGTH
                        }
                    }
                }
                val strength = s.coerceIn(0f, 1f)
                out.strength[i] = strength
                if (mode == BodyRenderMode.HOLOGRAM) {
                    out.fill[i] = Fill.FADE
                    out.holo[i] = 1f
                    out.alpha[i] = (HOLO_BASE_ALPHA * (0.5f + strength) * (if (style.dark) 1f else 2.6f)).coerceIn(0.05f, 0.9f)
                    out.setBase(i, if (style.dark) color else lerp(Color.Black, color, 0.55f))
                    out.setRim(i, if (style.dark) lerp(color, Color.White, 0.6f) else lerp(color, Color.Black, 0.5f))
                } else if (info.isBone) {
                    out.fill[i] = Fill.LIT
                    out.alpha[i] = 1f
                    out.setBase(i, lerp(Color.Black, color, 0.7f))
                } else {
                    out.fill[i] = Fill.FIBRE
                    out.alpha[i] = 1f
                    out.strength[i] = if (selective && styledCount > 0 && s <= BACKGROUND_STRENGTH) strength else strength.coerceAtLeast(0.6f)
                    if (style.dark) {
                        out.setBase(i, lerp(Color.Black, color, 0.24f))
                        out.setStripe(i, lerp(color, Color.White, 0.25f))
                    } else {
                        out.setBase(i, lerp(Color.White, color, 0.3f))
                        out.setStripe(i, lerp(Color.Black, color, 0.5f))
                    }
                }
            }
        }
    }
}

package com.ashrdev.aznd.ui.body3d

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.ashrdev.aznd.domain.workout.Muscle

enum class BodyRenderMode(val label: String) {
    /** Opaque parts, lit, with the fibres of every muscle. */
    TEXTURED("Textured"),

    /** Opaque parts, lit, with nothing on them: only the shapes. */
    SOLID("Solid"),

    /** Parts that are not styled are drawn almost transparent, so styled ones and bones show through. */
    XRAY("X-ray"),

    /** Every visible part as edges only; styled parts are also filled. */
    WIREFRAME("Wireframe"),

    /** No fills: fibre hatching along every muscle plus faint silhouettes, in the group hues. */
    FIBRE_LINES("Fibres"),

    /** Translucent fills that glow towards their silhouettes, layered back to front in the group hues. */
    HOLOGRAM("Hologram");

    /** True for the looks that draw lines or glow instead of a lit surface. */
    val isLinework: Boolean get() = this == FIBRE_LINES || this == HOLOGRAM
}

/** How one part (or a whole group of them) is drawn. */
data class PartStyle(
    val color: Color,
    val alpha: Float = 1f,
    val wireframe: Boolean = false,
    val visible: Boolean = true
)

/**
 * What the body looks like. A part takes the first style that applies: [byPart] (exact part name or the
 * name without _left/_right), then [byMuscle], then [byGroup], then [muscleBase]; bones use [bone].
 * Bones are only drawn when [showBones] is set.
 */
data class BodyStyle(
    /** Null follows the draw type of the 3D Model settings; a mode here is forced for this view. */
    val mode: BodyRenderMode? = null,
    val showBones: Boolean = false,
    val muscleBase: PartStyle,
    val bone: PartStyle,
    val byMuscle: Map<Muscle, PartStyle> = emptyMap(),
    val byGroup: Map<MuscleGroup, PartStyle> = emptyMap(),
    val byPart: Map<String, PartStyle> = emptyMap(),
    /** Hue of every group, used by the line and hologram looks for muscles that are not styled. */
    val groupTint: Map<MuscleGroup, Color> = emptyMap(),
    val deepTint: Color = Color.Unspecified,
    val dark: Boolean = true
)

/** Colours the ready-made [BodyStyles] are built from. */
class BodyColors(
    val dark: Boolean,
    val neutralMuscle: Color,
    val bone: Color,
    val accent: Color,
    val deep: Color,
    private val groupHue: Map<MuscleGroup, Float>
) {
    /** Colour of a whole group. */
    fun group(g: MuscleGroup): Color = hsl(groupHue.getValue(g), 0f)

    /** Colour of one muscle: its group's hue, with the lightness spread over the group's muscles. */
    fun muscle(m: Muscle): Color {
        val members = Muscle.values().filter { it.group == m.group }
        val spread = if (members.size > 1) members.indexOf(m) / (members.size - 1f) - 0.5f else 0f
        return hsl(groupHue.getValue(m.group), spread * 0.2f)
    }

    private fun hsl(hue: Float, lightnessShift: Float): Color {
        val s = if (dark) 0.58f else 0.62f
        val l = (if (dark) 0.60f else 0.46f) + lightnessShift
        return Color.hsl(hue, s, l.coerceIn(0.2f, 0.85f))
    }

    companion object {
        private val groups = MuscleGroup.values()

        fun from(scheme: ColorScheme): BodyColors {
            val dark = scheme.background.luminance() < 0.5f
            val hues = groups.withIndex().associate { (i, g) -> g to (i * 360f / groups.size + 8f) % 360f }
            return BodyColors(
                dark = dark,
                neutralMuscle = lerp(scheme.surfaceVariant, scheme.onSurface, if (dark) 0.35f else 0.25f),
                bone = if (dark) Color(0xFFE9E4D6) else Color(0xFFD8D0BA),
                accent = scheme.primary,
                deep = if (dark) Color(0xFF8C9BD6) else Color(0xFF5A6AA8),
                groupHue = hues
            )
        }
    }
}

@Composable
fun rememberBodyColors(): BodyColors {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) { BodyColors.from(scheme) }
}

/** Ready-made styles. */
object BodyStyles {
    private fun base(c: BodyColors, mode: BodyRenderMode?, bones: Boolean) = BodyStyle(
        mode = mode,
        showBones = bones,
        muscleBase = PartStyle(c.neutralMuscle),
        bone = PartStyle(c.bone),
        groupTint = MuscleGroup.values().associateWith { c.group(it) },
        deepTint = c.deep,
        dark = c.dark
    )

    /** Every muscle in its group's colour. */
    fun groups(c: BodyColors, mode: BodyRenderMode? = null, showBones: Boolean = false): BodyStyle =
        base(c, mode, showBones).copy(byMuscle = Muscle.values().associateWith { PartStyle(c.muscle(it)) })

    /** One colour for every muscle. */
    fun neutral(c: BodyColors, mode: BodyRenderMode? = null, showBones: Boolean = false): BodyStyle =
        base(c, mode, showBones)

    /** Primary muscles in the accent colour, secondary ones in a lighter mix of it, the rest neutral. */
    fun exercise(
        c: BodyColors,
        primary: Set<Muscle>,
        secondary: Set<Muscle>,
        mode: BodyRenderMode? = null,
        showBones: Boolean = false
    ): BodyStyle {
        val light = PartStyle(lerp(c.accent, c.neutralMuscle, 0.45f))
        val map = HashMap<Muscle, PartStyle>()
        secondary.forEach { map[it] = light }
        primary.forEach { map[it] = PartStyle(c.accent) }
        return base(c, mode, showBones).copy(byMuscle = map)
    }

    /** Muscles from neutral (0) to the accent colour (1). Muscles missing from [values] stay neutral. */
    fun heatmap(
        c: BodyColors,
        values: Map<Muscle, Float>,
        mode: BodyRenderMode? = null,
        showBones: Boolean = false
    ): BodyStyle = base(c, mode, showBones).copy(
        byMuscle = values.mapValues { (_, v) -> PartStyle(lerp(c.neutralMuscle, c.accent, v.coerceIn(0f, 1f))) }
    )
}

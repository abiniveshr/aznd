package com.ashrdev.aznd.ui.body3d

/**
 * Muscles that reach from one bone to another: each end stays on its bone however far the bones go, and the fibres between them share the way out. How far a vertex
 * is along the fibres says how much it goes with the far end.
 */
internal class MuscleSpans(private val asset: BodyAsset, private val rig: PoseRig) {
    /** [end] is where the muscle ends, [not] are bones its start does not hang on, [from] and [full] where the far end begins to pull and has it all. [root] swings along with the end but turns less about itself, -1 for none. */
    class Span(val end: Int, val not: Set<Int>, val from: Float, val full: Float, val straight: Float, val start: Set<Int>, val root: Int)

    private val t = asset.along
    private val of = arrayOfNulls<Span>(asset.vertexCount)

    /** What the start hangs on where the file gives everything to the far end, by height. */
    private val spine = rig.names.withIndex().filter { it.value.startsWith("spine_") || it.value == "pelvis" }.map { it.index }

    init {
        if (t != null) for (part in asset.parts) {
            if (part.isBone) continue
            val side = when {
                part.name.endsWith("_left") -> "_l"
                part.name.endsWith("_right") -> "_r"
                else -> continue
            }
            val row = TABLE.firstOrNull { part.name.startsWith(it.muscle) } ?: continue
            val limb = listOf("clavicle", "scapula", "shoulder_half", "upper_arm").map { rig.index(it + side) }
            val start = row.start.map { rig.index(it + side) }.toSet()
            val span = Span(rig.index(row.end + side), limb.toSet() - start, row.from, row.full, row.straight, start, if (row.end == "upper_arm") rig.index("shoulder_half$side") else -1)
            of.fill(span, part.vertexStart, part.vertexStart + part.vertexCount)
        }
    }

    fun of(v: Int): Span? = of[v]

    /** How much the vertex [v] goes with the far end of [span]. */
    fun far(span: Span, v: Int): Float = PoseRig.ease((checkNotNull(t)[v] - span.from) / (span.full - span.from))

    /** [all] has the shares the file gives the vertex [v]; with [far] at 0 it gets those of the start alone. */
    fun share(span: Span, all: FloatArray, v: Int, far: Float = far(span, v)) {
        val t = checkNotNull(t)
        var sum = 0f
        for (b in all.indices) {
            if (b in span.not || span.start.isNotEmpty() && b !in span.start) all[b] = 0f
            sum += all[b]
        }
        if (sum < 0.02f) {
            all.fill(0f)
            if (span.start.isNotEmpty()) all[span.start.first()] = 1f else {
                val z = asset.positions[v * 3 + 2]
                all[spine.minBy { b -> kotlin.math.abs((asset.bones[b].head[2] + asset.bones[b].tail[2]) / 2f - z) }] = 1f
            }
            sum = 1f
        }
        for (b in all.indices) all[b] *= (1f - far) / sum
        if (span.root < 0) all[span.end] += far else {
            // the arm turns about itself under the belly, which only swings along; the tendon has all of the turn
            val turned = PoseRig.ease((t[v] - 0.45f) / 0.5f)
            all[span.root] += far * (1f - turned)
            all[span.end] += far * turned
        }
    }

    private class Row(val muscle: String, val end: String, val from: Float, val full: Float, val straight: Float, val start: List<String> = emptyList())

    private companion object {
        val TABLE = listOf(
            Row("deltoid_front", "upper_arm", 0.02f, 0.95f, 0.05f, listOf("clavicle", "scapula")),
            Row("deltoid_side", "upper_arm", 0.02f, 0.95f, 0.05f, listOf("scapula")),
            Row("deltoid_rear", "upper_arm", 0.02f, 0.95f, 0.05f, listOf("scapula")),
            Row("pectoralis_major", "upper_arm", 0.20f, 0.97f, 0.55f),
            Row("latissimus_dorsi", "upper_arm", 0.45f, 0.97f, 0.55f),
            Row("teres_major", "upper_arm", 0.05f, 0.95f, 0.55f, listOf("scapula")),
            Row("coracobrachialis", "upper_arm", 0.03f, 0.75f, 0.4f, listOf("scapula")),
            Row("pectoralis_minor", "scapula", 0.05f, 0.95f, 0.8f),
            Row("serratus_anterior", "scapula", 0.10f, 0.95f, 0.8f),
            Row("rhomboids", "scapula", 0.03f, 0.95f, 0.8f),
            Row("levator_scapulae", "scapula", 0.05f, 0.95f, 0.8f),
            Row("trapezius_middle", "scapula", 0.05f, 0.90f, 0.7f),
            Row("trapezius_lower", "scapula", 0.10f, 0.95f, 0.7f),
            Row("trapezius_upper", "clavicle", 0.15f, 0.95f, 0.7f)
        )
    }
}

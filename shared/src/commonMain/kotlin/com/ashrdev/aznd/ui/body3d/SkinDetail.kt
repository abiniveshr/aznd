package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * What the skin needs per vertex besides the shape: where it is on the resting body, what colour the place has, how the muscle under it runs and how deep a
 * furrow it lies in. [hitOn] and [hitAt] say what of [body], the model the skin was bound to, lies right under each vertex.
 */
internal class SkinDetail(private val asset: SkinAsset, private val body: BodyAsset, private val hitOn: IntArray, private val hitAt: FloatArray) {
    private val n = asset.count
    private val rest = asset.rest
    private val restNormals by lazy { normals(rest) }

    /** The veins last asked for, and how far every vertex is from them. */
    private var veins: Triple<VeinPlan, SkinVeins, FloatArray>? = null

    fun veins(plan: VeinPlan): SkinVeins = grown(plan).second

    private fun grown(plan: VeinPlan) = veins?.takeIf { it.first == plan } ?: SkinVeins(asset, body, restNormals, plan).let { Triple(plan, it, it.distances()) }.also { veins = it }

    private fun normals(p: FloatArray): FloatArray {
        val out = FloatArray(n * 3)
        val q = asset.quads
        for (f in 0 until q.size / 4) {
            val a = q[f * 4] * 3
            val b = q[f * 4 + 1] * 3
            val c = q[f * 4 + 2] * 3
            val d = q[f * 4 + 3] * 3
            val ux = p[c] - p[a]
            val uy = p[c + 1] - p[a + 1]
            val uz = p[c + 2] - p[a + 2]
            val wx = p[d] - p[b]
            val wy = p[d + 1] - p[b + 1]
            val wz = p[d + 2] - p[b + 2]
            val x = uy * wz - uz * wy
            val y = uz * wx - ux * wz
            val z = ux * wy - uy * wx
            for (i in intArrayOf(a, b, c, d)) {
                out[i] += x
                out[i + 1] += y
                out[i + 2] += z
            }
        }
        for (v in 0 until n) {
            val l = sqrt(out[v * 3] * out[v * 3] + out[v * 3 + 1] * out[v * 3 + 1] + out[v * 3 + 2] * out[v * 3 + 2]).coerceAtLeast(1e-9f)
            for (k in v * 3 until v * 3 + 3) out[k] /= l
        }
        return out
    }

    private fun near(v: Int, x: Float, y: Float, z: Float, rx: Float, ry: Float = rx, rz: Float = rx): Float {
        val a = (abs(rest[v * 3]) - x) / rx
        val b = (rest[v * 3 + 1] - y) / ry
        val c = (rest[v * 3 + 2] - z) / rz
        val d = a * a + b * b + c * c
        return if (d > 9f) 0f else exp(-d)
    }

    /** Of the vertices of an outfit, the value of a skin vertex, and between two of them for the clothes. */
    private fun spread(mesh: SkinMesh, values: FloatArray, width: Int): FloatArray {
        val outfit = mesh.outfit
        val out = values.copyOf(mesh.count * width)
        for (c in outfit.from.indices) for (k in 0 until width) {
            out[(n + c) * width + k] = values[outfit.from[c] * width + k] * (1f - outfit.share[c]) + values[outfit.to[c] * width + k] * outfit.share[c]
        }
        mesh.fill(out, width)
        return out
    }

    /** Rest position and the distance to the nearest vein, m: four numbers a vertex. */
    fun place(mesh: SkinMesh, plan: VeinPlan): FloatArray {
        val far = grown(plan).third
        return spread(mesh, FloatArray(n * 4) { val v = it / 4; if (it % 4 < 3) rest[v * 3 + it % 4] else far[v] }, 4)
    }

    /** Rest normal and how thin the part is for light to pass through: four numbers a vertex. */
    fun thin(mesh: SkinMesh): FloatArray {
        val up = restNormals
        val out = FloatArray(n * 4)
        for (v in 0 until n) {
            for (k in 0 until 3) out[v * 4 + k] = up[v * 3 + k]
            val x = abs(rest[v * 3])
            val y = rest[v * 3 + 1]
            val z = rest[v * 3 + 2]
            var t = 0f
            if (x > 0.074f && z in 1.555f..1.635f && y in -0.04f..0.05f) t = ((x - 0.074f) / 0.008f).coerceAtMost(1f)
            t = max(t, 0.7f * min(1f, 1.6f * near(v, 0.012f, -0.103f, 1.560f, 0.009f)))
            val eye = sqrt((x - EYE_X) * (x - EYE_X) + (y - EYE_Y) * (y - EYE_Y) + (z - EYE_Z) * (z - EYE_Z))
            if (!asset.eye[v] && eye < 0.019f) t = max(t, 0.45f)
            if (x > 0.2f && z < 0.775f && z > 0.65f) t = max(t, 0.35f)
            out[v * 4 + 3] = t
        }
        return spread(mesh, out, 4)
    }

    /** The colour of every place as half the multiplier, and how much it gets stretch marks: four bytes a vertex. */
    fun regions(mesh: SkinMesh, choice: SkinChoice): ByteArray {
        val up = restNormals
        val out = ByteArray(mesh.count * 4)
        val tone = choice.tone
        val of = SkinTone.Region.entries.associateWith { SkinTone.region(tone, it) }
        val stage = choice.finish == Finish.STAGE_TAN
        val woman = mesh.woman
        val m = FloatArray(n * 4)
        val c = FloatArray(3)
        fun put(region: SkinTone.Region, w: Float) {
            if (w <= 0f) return
            val r = of.getValue(region)
            val f = w.coerceAtMost(1f)
            for (k in 0 until 3) c[k] *= 1f + (r[k] - 1f) * f
        }
        for (v in 0 until n) {
            c.fill(1f)
            val x = abs(rest[v * 3])
            val y = rest[v * 3 + 1]
            val z = rest[v * 3 + 2]
            val ny = up[v * 3 + 1]
            val hand = x > 0.2f && z < 0.865f && z > 0.65f
            val head = ((z - 1.47f) / 0.03f).coerceIn(0f, 1f)
            put(SkinTone.Region.FACE, head * ((0.01f - y) / 0.05f).coerceIn(0f, 1f))
            put(SkinTone.Region.CHEEKS, 0.75f * max(near(v, 0.047f, -0.082f, 1.558f, 0.022f), max(near(v, 0f, -0.113f, 1.570f, 0.015f), 0.8f * near(v, 0.088f, 0.01f, 1.595f, 0.022f, 0.03f, 0.035f))))
            var joint = max(near(v, 0.222f, 0.085f, 1.095f, 0.032f, 0.05f, 0.032f), near(v, 0.069f, -0.045f, 0.445f, 0.040f, 0.04f, 0.045f))
            // knuckles on the back of the hand
            if (hand && ny > 0f) for (i in 0 until 4) joint = max(joint, near(v, KNUCKLES[i * 3], KNUCKLES[i * 3 + 1] + 0.012f, KNUCKLES[i * 3 + 2], 0.011f))
            put(SkinTone.Region.JOINTS, joint * 0.85f)
            val palm = if (hand) ((-ny - 0.05f) / 0.35f).coerceIn(0f, 1f) * ((0.865f - z) / 0.065f).coerceIn(0f, 1f) else 0f
            val sole = if (z < 0.035f) ((-up[v * 3 + 2] - 0.3f) / 0.4f).coerceIn(0f, 1f) else 0f
            val arm = if (asset.armed[v] >= 0.5f) ((1.14f - z) / 0.1f).coerceIn(0f, 1f) else 0f
            val neck = if (asset.armed[v] < 0.5f) ((z - 1.43f) / 0.04f).coerceIn(0f, 1f) else 0f
            val sun = max(arm, neck) * (1f - palm)
            put(SkinTone.Region.SUN, sun * choice.tanLine)
            // where longer clothes than these would keep the sun off
            val hidden = max(asset.shorts[v], if (woman) asset.bra[v] else -1f)
            put(SkinTone.Region.COVERED, ((hidden + 0.05f) / 0.04f).coerceIn(0f, 1f) * choice.tanLine)
            if (stage) for (k in 0 until 3) c[k] += (1f - c[k]) * 0.6f
            put(SkinTone.Region.PALMS, max(palm, sole))
            if (stage) for (k in 0 until 3) c[k] *= 1f + (1f / SkinTone.tan(k) - 1f) * 0.8f * max(palm, sole)
            var marks = near(v, 0.135f, 0.0f, 1.07f, 0.045f, 0.09f, 0.065f)
            marks = max(marks, near(v, 0.055f, -0.10f, 0.975f, 0.055f, 0.05f, 0.045f))
            marks = max(marks, near(v, 0.165f, 0.035f, 0.93f, 0.05f, 0.08f, 0.055f))
            marks = max(marks, near(v, 0.025f, -0.01f, 0.73f, 0.035f, 0.07f, 0.09f))
            marks = max(marks, near(v, 0.19f, 0.0f, 1.26f, 0.035f, 0.05f, 0.05f))
            if (!woman) marks = max(marks, near(v, 0.16f, -0.075f, 1.335f, 0.035f, 0.045f, 0.035f))
            for (k in 0 until 3) m[v * 4 + k] = c[k]
            m[v * 4 + 3] = if (z > 1.5f) 0f else marks
        }
        val all = spread(mesh, m, 4)
        for (i in all.indices) out[i] = ((if (i % 4 == 3) all[i] else all[i] * 0.5f) * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
        return out
    }

    // ---- the muscle under the skin

    private val propensity: FloatArray
    private val across = FloatArray(n)
    val along = FloatArray(n)

    /** How much of the fibres of the muscle right under a vertex can show at all. */
    val fibred = FloatArray(n)

    init {
        val points = body.vertexCount
        val part = IntArray(points) { -1 }
        propensity = FloatArray(body.parts.size)
        body.parts.forEachIndexed { i, p ->
            part.fill(i, p.vertexStart, p.vertexStart + p.vertexCount)
            propensity[i] = if (p.isBone) 0f else STRIATED.entries.firstOrNull { p.name.startsWith(it.key) }?.value ?: 0f
        }
        // bundles show only for a model that says which way they run
        val strands = body.extra?.strands
        val tendon = body.extra?.tendon
        val of = IntArray(n) { v ->
            val a = hitOn[v * 3]
            if (a < 0 || part[a] != part[hitOn[v * 3 + 1]] || part[a] != part[hitOn[v * 3 + 2]]) -1 else part[a]
        }
        val mixed = BooleanArray(n)
        val q = asset.quads
        for (f in 0 until q.size / 4) {
            if ((1..3).any { of[q[f * 4 + it]] != of[q[f * 4]] }) for (k in 0 until 4) mixed[q[f * 4 + k]] = true
        }
        if (strands != null) for (v in 0 until n) {
            if (of[v] < 0 || mixed[v] || asset.eye[v]) continue
            val g = hitAt[v * 2]
            val h = hitAt[v * 2 + 1]
            val a = hitOn[v * 3]
            val b = hitOn[v * 3 + 1]
            val c = hitOn[v * 3 + 2]
            across[v] = strands[a * 2] * (1f - g - h) + strands[b * 2] * g + strands[c * 2] * h
            along[v] = strands[a * 2 + 1] * (1f - g - h) + strands[b * 2 + 1] * g + strands[c * 2 + 1] * h
            val cord = if (tendon == null) 0f else tendon[a] * (1f - g - h) + tendon[b] * g + tendon[c] * h
            fibred[v] = propensity[of[v]] * (1f - 1.5f * cord).coerceIn(0f, 1f)
        }
        // the net bends the bundles from vertex to vertex; in people they run even
        val links = asset.fine.links
        repeat(8) {
            for (field in arrayOf(across, along)) {
                val old = field.copyOf()
                for (v in 0 until n) if (fibred[v] > 0f) {
                    var sum = 0f
                    var count = 0
                    for (e in links.start[v] until links.start[v + 1]) links.next[e].let { u -> if (fibred[u] > 0f && of[u] == of[v] && abs(old[u] - old[v]) < 0.03f) sum += old[u].also { count++ } }
                    if (count >= 3) field[v] = 0.4f * old[v] + 0.6f * sum / count
                }
            }
        }
        // all of a pectoral is one fan that closes at the upper arm, whatever pieces the model has it in
        val chest = FloatArray(n) { v -> if (of[v] >= 0 && body.parts[of[v]].name.startsWith("pectoralis_major") && !asset.eye[v]) 1f else 0f }
        val inside = links.even(links.even(chest, 1, 6, 0.6f), 1, 2, 0.6f)
        for (v in 0 until n) if (chest[v] > 0f || inside[v] > 0.5f) {
            val x = FAN_X - abs(rest[v * 3])
            val z = rest[v * 3 + 2] - FAN_Z
            across[v] = FAN_WIDE * atan2(z, x)
            along[v] = sqrt(x * x + z * z)
            // it runs out before the borders
            fibred[v] = ((inside[v] - 0.55f) / 0.35f).coerceIn(0f, 1f)
        }
        // where the coordinate jumps between neighbours it would draw rings, not fibres
        val jumps = BooleanArray(n)
        for (f in 0 until q.size / 4) for (k in 0 until 4) {
            val a = q[f * 4 + k]
            val b = q[f * 4 + (k + 1) % 4]
            if (fibred[a] <= 0f || fibred[b] <= 0f || chest[a] > 0f || chest[b] > 0f) continue
            val far = sqrt((0 until 3).sumOf { i -> (rest[a * 3 + i] - rest[b * 3 + i]).toDouble().pow(2) }).toFloat()
            if (abs(across[a] - across[b]) > 1.6f * far + JUMP) {
                jumps[a] = true
                jumps[b] = true
            }
        }
        for (v in 0 until n) if (jumps[v]) fibred[v] = 0f
    }

    /** The mean length of the edges round every vertex of the resting skin. */
    private val span: FloatArray by lazy {
        val sum = FloatArray(n)
        val count = IntArray(n)
        val q = asset.quads
        for (f in 0 until q.size / 4) for (k in 0 until 4) {
            val a = q[f * 4 + k]
            val b = q[f * 4 + (k + 1) % 4]
            val dx = rest[a * 3] - rest[b * 3]
            val dy = rest[a * 3 + 1] - rest[b * 3 + 1]
            val dz = rest[a * 3 + 2] - rest[b * 3 + 2]
            val d = sqrt(dx * dx + dy * dy + dz * dz)
            sum[a] += d
            sum[b] += d
            count[a]++
            count[b]++
        }
        FloatArray(n) { if (count[it] == 0) 0.008f else max(0.003f, sum[it] / count[it]) }
    }

    /** The coordinate along the bundles under every vertex, m. */
    fun along(mesh: SkinMesh): FloatArray = spread(mesh, along, 1)

    /**
     * What changes with the shape, four numbers a vertex: the coordinate across the fibres under it (m), how much they show, how round the skin is (1/m) and
     * how open it lies (1 = not in a furrow). [layer] is the thickness of the fat.
     */
    fun frame(mesh: SkinMesh, positions: FloatArray, normals: FloatArray, layer: FloatArray, thick: FloatArray, beard: FloatArray): FloatArray {
        val links = asset.fine.links
        val skin = positions.copyOf(n * 3)
        val close = links.even(skin, 3, 1, 0.6f)
        val wider = links.even(close, 3, 5, 0.6f)
        val wide = links.even(wider, 3, 16, 0.6f)
        fun depth(level: FloatArray, v: Int) =
            (level[v * 3] - skin[v * 3]) * normals[v * 3] + (level[v * 3 + 1] - skin[v * 3 + 1]) * normals[v * 3 + 1] + (level[v * 3 + 2] - skin[v * 3 + 2]) * normals[v * 3 + 2]
        val curve = links.even(FloatArray(n) { v -> (abs(depth(close, v)) * 4f / (span[v] * span[v])).coerceAtMost(400f) }, 1, 2, 0.5f)
        // a layer cannot follow detail much finer than its own thickness
        val shown = links.even(FloatArray(n) { v -> fibred[v] * exp(-2f * PI.toFloat() * (thick[v] - DERMIS).coerceAtLeast(0f) / BUNDLE) }, 1, 2, 0.5f)
        val shut = links.even(
            FloatArray(n) { v ->
                val thin = ((0.022f - layer[v]) / 0.018f).coerceIn(0f, 1f)
                // a narrow furrow, and the wider hollow between two muscles
                val narrow = ((depth(wider, v) - 0.00012f) / 0.0016f).coerceIn(0f, 1f)
                val broad = ((depth(wide, v) - 0.0006f) / 0.0075f).coerceIn(0f, 1f)
                (0.45f * narrow + 0.5f * broad).coerceAtMost(0.8f) * (0.3f + 0.7f * thin)
            }, 1, 1, 0.5f
        )
        val out = FloatArray(n * 4)
        for (v in 0 until n) {
            // no muscle shows on the head: there the number is how much of a beard grows
            val head = rest[v * 3 + 2] > HEAD && asset.armed[v] < 0.5f
            out[v * 4] = if (head) beard[v] else across[v]
            out[v * 4 + 1] = if (fibred[v] <= 0f || head) 0f else shown[v]
            out[v * 4 + 2] = curve[v]
            out[v * 4 + 3] = if (asset.eye[v]) 1f else 1f - shut[v]
        }
        val all = spread(mesh, out, 4)
        for (c in n until mesh.count) if (mesh.isCloth(c)) {
            all[c * 4 + 1] = 0f
            all[c * 4 + 3] = 1f
        }
        return all
    }

    companion object {
        private const val JUMP = 0.001f

        /** Where the head begins, for what is drawn on it alone. */
        private const val HEAD = 1.47f

        /** Where the fan of the pectoral closes, and how wide its bundles are there, m. */
        private const val FAN_X = 0.215f
        private const val FAN_Z = 1.350f
        private const val FAN_WIDE = 0.110f
        private const val EYE_X = 0.0325f
        private const val EYE_Y = -0.0655f
        private const val EYE_Z = 1.5925f

        /** Index, middle, ring and little finger at rest, left. */
        val KNUCKLES = floatArrayOf(0.296f, -0.034f, 0.774f, 0.276f, -0.034f, 0.775f, 0.254f, -0.038f, 0.781f, 0.235f, -0.040f, 0.789f)

        /** Width of the bundles that show through skin, m. */
        private const val BUNDLE = 0.008f

        /** The skin itself, which follows what is under it, m. */
        private const val DERMIS = 0.001f

        /** How clearly the bundles of a muscle show on very lean people. */
        private val STRIATED = mapOf(
            "pectoralis_major" to 1f, "deltoid" to 1f, "triceps" to 0.9f, "gluteus_maximus" to 0.9f, "quadriceps" to 0.9f, "trapezius" to 0.7f,
            "latissimus" to 0.5f, "gluteus_medius" to 0.5f, "hamstrings" to 0.5f, "gastrocnemius" to 0.4f, "abdominal_obliques" to 0.4f, "adductors" to 0.4f,
            "serratus_anterior" to 0.3f, "biceps_brachii" to 0.4f, "brachioradialis" to 0.3f, "wrist_" to 0.3f, "finger_" to 0.3f, "forearm_" to 0.3f,
            "rectus_abdominis" to 0.15f
        )
    }
}

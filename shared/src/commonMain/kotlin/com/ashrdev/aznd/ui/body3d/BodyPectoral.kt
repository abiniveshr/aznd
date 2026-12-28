package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * The growth of the pectoralis major. It thickens as one plate from the clavicle to its lower border, most in the lower third over the fourth and fifth rib and hardly
 * less above, so the ribs under it give the side view its long slope. It runs out towards the breastbone, towards the arm and under the deltoid. Worked out on the
 * resting model of every level of detail. A chest smaller than the resting one keeps the bundled shape, run backwards.
 */
internal object BodyPectoral {
    private const val MOST = 0.032f
    private val REGIONS = listOf("lower", "mid", "upper").map { "pectoralis_major_$it" }

    /** Distance from the middle, and there the height of the lower border and of the upper end, metres. */
    private val LOW_X = floatArrayOf(0f, .03f, .055f, .08f, .11f, .14f, .16f, .175f, .19f, .21f)
    private val LOW = floatArrayOf(1.240f, 1.225f, 1.208f, 1.200f, 1.205f, 1.225f, 1.262f, 1.298f, 1.317f, 1.330f)
    private val TOP_X = floatArrayOf(0f, .03f, .10f, .13f, .16f, .19f, .21f)
    private val TOP = floatArrayOf(1.390f, 1.412f, 1.414f, 1.408f, 1.397f, 1.380f, 1.366f)

    /** The share of the growth from the lower border (0) to the clavicle (1), and from the breastbone to the arm in metres. */
    private val UP_X = floatArrayOf(0f, .08f, .18f, .30f, .42f, .58f, .74f, .88f, 1f)
    private val UP = floatArrayOf(.08f, .42f, .76f, .95f, 1f, .96f, .84f, .66f, .30f)
    private val OUT_X = floatArrayOf(0f, .012f, .035f, .065f, .095f, .125f, .15f, .175f, .20f)
    private val OUT = floatArrayOf(.10f, .28f, .62f, .88f, .96f, 1f, .86f, .52f, .12f)

    private const val OUTSIDE = 0.30f
    private const val INSIDE = -0.20f

    /** The length of an edge, metres, the rounds of averaging are meant for: a finer mesh takes more, so they reach equally far. */
    private const val EDGE = 0.006f

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** The height of the lower border of the resting chest, [u] metres from the middle. */
    fun lower(u: Float): Float = curve(u.coerceIn(0f, 0.21f), LOW_X, LOW)

    /** The height of the upper end of the resting chest, [u] metres from the middle. */
    fun upper(u: Float): Float = curve(u.coerceIn(0f, 0.21f), TOP_X, TOP)

    fun curve(x: Float, at: FloatArray, value: FloatArray): Float {
        var i = 1
        while (i < at.size - 1 && x > at[i]) i++
        return value[i - 1] + (value[i] - value[i - 1]) * ease((x - at[i - 1]) / (at[i] - at[i - 1]))
    }

    fun grown(set: BodyMorphSet, parts: List<BodyPart>, positions: FloatArray, indices: IntArray): BodyMorphSet {
        val delta = HashMap<Int, FloatArray>()
        for (side in listOf("left", "right")) {
            val own = REGIONS.map { r -> parts.firstOrNull { it.name == "${r}_$side" } ?: return set }
            grow(own, positions, indices, if (side == "left") 1f else -1f, delta)
        }
        val more = ArrayList<BodyMorph>()
        val morphs = set.morphs.map { m ->
            if (m.kind != BodyMorph.HYPER || REGIONS.none { m.name.startsWith(it) }) return@map m
            val part = parts.first { it.name == m.name }
            // each region moves its own vertices; what the bundled shape pushes aside beside the muscle stays
            val beside = m.vertex.indices.filter { m.vertex[it] !in delta }
            val vertex = IntArray(beside.size + part.vertexCount) { if (it < beside.size) m.vertex[beside[it]] else part.vertexStart + it - beside.size }
            val d = FloatArray(vertex.size * 3)
            for (i in vertex.indices) for (k in 0 until 3) d[i * 3 + k] = if (i < beside.size) m.delta[beside[i] * 3 + k] else delta.getValue(vertex[i])[k]
            more += BodyMorph(m.name, BodyMorph.ATROPHY, m.drivers, m.vertex, FloatArray(m.delta.size) { -m.delta[it] })
            BodyMorph(m.name, m.kind, m.drivers, vertex, d)
        }
        val limits = more.associate { m -> m.name to set.limitOf(m.name).let { BodyMorphLimit(it.elite, it.floor, it.floor) } }
        return BodyMorphSet(morphs + more, set.limits + limits)
    }

    private fun grow(own: List<BodyPart>, positions: FloatArray, indices: IntArray, sign: Float, out: MutableMap<Int, FloatArray>) {
        // vertices at the same place are one point, across the three regions too
        val at = HashMap<Triple<Int, Int, Int>, Int>()
        val local = HashMap<Int, Int>()
        val first = ArrayList<Int>()
        for (p in own) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            fun q(k: Int) = (positions[v * 3 + k] * 1e6f).roundToInt()
            local[v] = at.getOrPut(Triple(q(0), q(1), q(2))) {
                first.add(v)
                first.size - 1
            }
        }
        val n = first.size
        val corners = own.flatMap { p -> (p.triStart * 3 until (p.triStart + p.triCount) * 3).map { local.getValue(indices[it]) } }.toIntArray()
        fun x(p: Int, k: Int) = positions[first[p] * 3 + k]
        val beside = IntArray(n)
        for (c in corners) beside[c] += 2
        val edges = FloatArray(corners.size / 3) { t ->
            var sum = 0f
            for (k in 0..2) (x(corners[t * 3], k) - x(corners[t * 3 + 1], k)).let { sum += it * it }
            sum
        }.also { it.sort() }
        val scale = EDGE * EDGE / edges[edges.size / 2]
        fun rounds(r: Int) = (r * scale).roundToInt().coerceAtLeast(1)
        fun spread(values: FloatArray, times: Int, fixed: BooleanArray? = null): FloatArray {
            var from = values
            repeat(times) {
                val to = FloatArray(n)
                for (t in corners.indices step 3) {
                    val a = corners[t]
                    val b = corners[t + 1]
                    val c = corners[t + 2]
                    to[a] += from[b] + from[c]
                    to[b] += from[c] + from[a]
                    to[c] += from[a] + from[b]
                }
                for (p in 0 until n) to[p] = if (fixed != null && fixed[p] || beside[p] == 0) from[p] else to[p] / beside[p]
                from = to
            }
            return from
        }
        val normal = FloatArray(n * 3)
        for (t in corners.indices step 3) {
            val a = corners[t]
            val b = corners[t + 1]
            val c = corners[t + 2]
            val ux = x(b, 0) - x(a, 0)
            val uy = x(b, 1) - x(a, 1)
            val uz = x(b, 2) - x(a, 2)
            val vx = x(c, 0) - x(a, 0)
            val vy = x(c, 1) - x(a, 1)
            val vz = x(c, 2) - x(a, 2)
            for (p in intArrayOf(a, b, c)) {
                normal[p * 3] += uy * vz - uz * vy
                normal[p * 3 + 1] += uz * vx - ux * vz
                normal[p * 3 + 2] += ux * vy - uy * vx
            }
        }
        // forwards at the breastbone, turned outwards towards the arm, a little upwards under the clavicle
        val way = FloatArray(n * 3)
        for (p in 0 until n) {
            val turned = 0.12f + 0.80f * ease((x(p, 0) * sign - 0.05f) / 0.13f)
            val a = sin(turned) * sign
            val b = -cos(turned)
            val c = 0.12f * ease((x(p, 2) - 1.27f) / 0.12f)
            val l = sqrt(a * a + b * b + c * c)
            way[p * 3] = a / l
            way[p * 3 + 1] = b / l
            way[p * 3 + 2] = c / l
        }
        val facing = spread(FloatArray(n) { p ->
            val a = normal[p * 3]
            val b = normal[p * 3 + 1]
            val c = normal[p * 3 + 2]
            (a * way[p * 3] + b * way[p * 3 + 1] + c * way[p * 3 + 2]) / sqrt(a * a + b * b + c * c).coerceAtLeast(1e-12f)
        }, rounds(2))
        val known = BooleanArray(n) { facing[it] > OUTSIDE || facing[it] < INSIDE }
        val share = spread(spread(FloatArray(n) { if (facing[it] > OUTSIDE) 1f else if (facing[it] < INSIDE) 0f else 0.5f }, rounds(60), known), rounds(3))
        val amount = FloatArray(n) { p ->
            val u = (x(p, 0) * sign).coerceIn(0f, 0.21f)
            val z = x(p, 2)
            val low = curve(u, LOW_X, LOW)
            val v = ((z - low) / (curve(u, TOP_X, TOP) - low)).coerceIn(0f, 1f)
            val under = 1f - 0.45f * ease((u - 0.085f) / 0.065f) * ease((z - 1.325f) / 0.055f)
            MOST * curve(v, UP_X, UP) * curve(u.coerceAtMost(0.2f), OUT_X, OUT) * share[p] * under
        }
        val d = Array(3) { k -> spread(FloatArray(n) { amount[it] * way[it * 3 + k] }, rounds(8)) }
        for ((v, p) in local) out[v] = FloatArray(3) { d[it][p] }
    }
}

/**
 * The lowest slip of the pectoralis major, which leaves the sheath of the rectus, is a thin sheet in life. The model has it as a round cord of its own below the
 * chest, so that the chest would get two lower borders. Every vertex of the slip is brought down to the face of it that lies on the ribs, in whatever form the body
 * has; towards the armpit, where it goes into the front fold, it keeps its thickness.
 */
internal class BodyPectoralSlip(private val asset: BodyAsset) {
    private class Sheet(val vertex: IntArray, val under: IntArray, val way: FloatArray, val much: FloatArray)

    private val sheets: List<Sheet> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val piece = headsOf(asset)
        val rest = asset.positions
        listOf("left" to 1f, "right" to -1f).mapNotNull { (side, sign) ->
            val part = asset.parts.firstOrNull { it.name == "pectoralis_major_lower_$side" } ?: return@mapNotNull null
            val pieces = (part.vertexStart until part.vertexStart + part.vertexCount).groupBy { piece[it] }.values.sortedByDescending { it.size }.take(2)
            if (pieces.size < 2) return@mapNotNull null
            val slip = pieces.minBy { list -> list.sumOf { rest[it * 3 + 2].toDouble() } / list.size }.toIntArray()
            // forwards at the breastbone, turned outwards towards the arm
            val way = FloatArray(slip.size * 2)
            for ((i, v) in slip.withIndex()) {
                val turned = 0.12f + 0.80f * ease((rest[v * 3] * sign - 0.05f) / 0.13f)
                way[i * 2] = sin(turned) * sign
                way[i * 2 + 1] = -cos(turned)
            }
            val under = IntArray(slip.size) { i ->
                val v = slip[i]
                var found = v
                var least = 0f
                for (u in slip) {
                    val x = rest[u * 3] - rest[v * 3]
                    val y = rest[u * 3 + 1] - rest[v * 3 + 1]
                    val z = rest[u * 3 + 2] - rest[v * 3 + 2]
                    val out = x * way[i * 2] + y * way[i * 2 + 1]
                    if (out < least && x * x + y * y + z * z - out * out < NEAR * NEAR) {
                        least = out
                        found = u
                    }
                }
                found
            }
            Sheet(slip, under, way, FloatArray(slip.size) { 1f - ease((rest[slip[it] * 3] * sign - FOLD) / 0.030f) })
        }
    }

    fun lay(points: FloatArray) {
        for (s in sheets) {
            val down = FloatArray(s.vertex.size) { i ->
                val v = s.vertex[i] * 3
                val u = s.under[i] * 3
                val depth = (points[v] - points[u]) * s.way[i * 2] + (points[v + 1] - points[u + 1]) * s.way[i * 2 + 1]
                ((depth - THICK).coerceAtLeast(0f) + TUCK) * s.much[i]
            }
            for ((i, v) in s.vertex.withIndex()) {
                points[v * 3] -= s.way[i * 2] * down[i]
                points[v * 3 + 1] -= s.way[i * 2 + 1] * down[i]
            }
        }
    }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    private companion object {
        /** How thick the sheet is left and how far it is tucked in, how far to the side its deep face is looked for, and where the armpit fold begins, metres. */
        const val THICK = 0.0015f
        const val TUCK = 0.004f
        const val NEAR = 0.014f
        const val FOLD = 0.150f
    }
}

/**
 * The chest of a man or woman is a broad flat slab, thickest low and outside, and not a ball. Where the muscle has grown, its front face is laid anew as one smooth
 * surface over its deep face on the ribs: by the place across and down it has a share of the slab's thickness, little by the breastbone and sloping back to the ribs
 * at one smooth lower border. The upper end of the rectus lies under it. What the chest loses in front the latissimus and the teres major gain at the side.
 */
internal class BodyPectoralSlab(private val asset: BodyAsset) {
    /** One side: the vertices of the chest, how much of a change each takes by the face it is on, its place across and down, and its thickness at rest. */
    private class Side(val sign: Float, val vertex: IntArray, val through: FloatArray, val across: FloatArray, val down: FloatArray, val wings: IntArray, val rectus: IntArray) {
        var rest = 0f
    }

    private val sides: List<Side> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val at = asset.positions
        listOf("left" to 1f, "right" to -1f).mapNotNull { (side, sign) ->
            fun of(vararg names: String) = asset.parts.filter { p -> names.any { p.name.startsWith(it) } && p.name.endsWith("_$side") }
                .flatMap { it.vertexStart until it.vertexStart + it.vertexCount }.toIntArray()
            val vertex = of("pectoralis_major_")
            if (vertex.isEmpty()) return@mapNotNull null
            // which face of the muscle a vertex is on, by where its surface looks
            val normal = FloatArray(at.size)
            for (part in asset.parts) if (part.name.startsWith("pectoralis_major_") && part.name.endsWith("_$side")) {
                for (t in part.triStart until part.triStart + part.triCount) {
                    val a = asset.indices[t * 3] * 3
                    val b = asset.indices[t * 3 + 1] * 3
                    val c = asset.indices[t * 3 + 2] * 3
                    val ux = at[b] - at[a]
                    val uy = at[b + 1] - at[a + 1]
                    val uz = at[b + 2] - at[a + 2]
                    val vx = at[c] - at[a]
                    val vy = at[c + 1] - at[a + 1]
                    val vz = at[c + 2] - at[a + 2]
                    for (p in intArrayOf(a, b, c)) {
                        normal[p] += uy * vz - uz * vy
                        normal[p + 1] += uz * vx - ux * vz
                        normal[p + 2] += ux * vy - uy * vx
                    }
                }
            }
            val facing = FloatArray(vertex.size) { i ->
                val p = vertex[i] * 3
                val turned = 0.12f + 0.80f * ease((at[p] * sign - 0.05f) / 0.13f)
                val l = sqrt(normal[p] * normal[p] + normal[p + 1] * normal[p + 1] + normal[p + 2] * normal[p + 2]).coerceAtLeast(1e-12f)
                ease(((normal[p] * sin(turned) * sign - normal[p + 1] * cos(turned)) / l + 0.45f) / 0.65f)
            }
            val through = FloatArray(vertex.size) { i ->
                var sum = 0f
                var count = 0
                for (j in vertex.indices) {
                    var far = 0f
                    for (k in 0..2) far += (at[vertex[j] * 3 + k] - at[vertex[i] * 3 + k]).let { it * it }
                    if (far < NEAR * NEAR) {
                        sum += facing[j]
                        count++
                    }
                }
                sum / count
            }
            val across = FloatArray(vertex.size) { at[vertex[it] * 3] * sign }
            val down = FloatArray(vertex.size) { at[vertex[it] * 3 + 2] }
            Side(sign, vertex, through, across, down, of("latissimus_dorsi", "teres_major"), of("rectus_abdominis")).also { s ->
                s.rest = thickness(at, s, deep(at, s))
            }
        }
    }

    /** A smooth surface through the deep face of one side, its depth by the place across and down. */
    private fun deep(points: FloatArray, s: Side): DoubleArray {
        val a = Array(TERMS) { DoubleArray(TERMS + 1) }
        val f = DoubleArray(TERMS)
        for (i in s.vertex.indices) {
            val weight = (1f - s.through[i]).toDouble().let { it * it } + 1e-4
            if (s.through[i] > 0.5f) continue
            val v = s.vertex[i] * 3
            terms(points[v] * s.sign, points[v + 2], f)
            for (r in 0 until TERMS) {
                for (c in 0 until TERMS) a[r][c] += weight * f[r] * f[c]
                a[r][TERMS] += weight * f[r] * points[v + 1]
            }
        }
        for (r in 0 until TERMS) a[r][r] += 1e-6
        for (p in 0 until TERMS) for (r in p + 1 until TERMS) {
            val by = a[r][p] / a[p][p]
            for (c in p..TERMS) a[r][c] -= by * a[p][c]
        }
        val out = DoubleArray(TERMS)
        for (r in TERMS - 1 downTo 0) {
            var sum = a[r][TERMS]
            for (c in r + 1 until TERMS) sum -= a[r][c] * out[c]
            out[r] = sum / a[r][r]
        }
        return out
    }

    private fun terms(x: Float, z: Float, to: DoubleArray) {
        val u = (x - 0.09f) / 0.08
        val w = (z - 1.32f) / 0.08
        to[0] = 1.0
        to[1] = u
        to[2] = u * u
        to[3] = u * u * u
        to[4] = w
        to[5] = w * w
        to[6] = u * w
        to[7] = u * u * w
    }

    private fun on(surface: DoubleArray, x: Float, z: Float, f: DoubleArray): Float {
        terms(x, z, f)
        var y = 0.0
        for (k in 0 until TERMS) y += surface[k] * f[k]
        return y.toFloat()
    }

    /** How thick the middle of the belly is over the deep face. */
    private fun thickness(points: FloatArray, s: Side, surface: DoubleArray): Float {
        val f = DoubleArray(TERMS)
        var sum = 0f
        var count = 0
        for (i in s.vertex.indices) {
            if (s.through[i] < 0.7f || s.across[i] < 0.06f || s.across[i] > 0.13f) continue
            val v = shareDown(s.across[i], s.down[i])
            if (v < 0.2f || v > 0.6f) continue
            val p = s.vertex[i] * 3
            sum += (on(surface, points[p] * s.sign, points[p + 2], f) - points[p + 1]).coerceAtLeast(0f)
            count++
        }
        return if (count == 0) 0f else sum / count
    }

    /** From the lower border (0) to the collarbone (1). */
    private fun shareDown(x: Float, z: Float): Float {
        val low = BodyPectoral.lower(x)
        return (z - low) / (BodyPectoral.upper(x) - low).coerceAtLeast(0.02f)
    }

    /** The vertices of the front of the breastbone. */
    private val sternum: IntArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val at = asset.positions
        asset.parts.filter { it.name == "rib_cage" }.flatMap { it.vertexStart until it.vertexStart + it.vertexCount }
            .filter { abs(at[it * 3]) < 0.014f && at[it * 3 + 1] < 0f && at[it * 3 + 2] > 1.2f }.toIntArray()
    }

    /** How far forward the breastbone reaches at every step of height. */
    private fun breast(points: FloatArray): FloatArray {
        val out = FloatArray(STEPS) { Float.MAX_VALUE }
        for (v in sternum) {
            val i = ((asset.positions[v * 3 + 2] - STEP_LOW) / STEP).toInt().coerceIn(0, STEPS - 1)
            out[i] = minOf(out[i], points[v * 3 + 1])
        }
        for (i in 1 until STEPS) if (out[i] == Float.MAX_VALUE) out[i] = out[i - 1]
        for (i in STEPS - 2 downTo 0) if (out[i] == Float.MAX_VALUE) out[i] = out[i + 1]
        return FloatArray(STEPS) { (out[maxOf(it - 1, 0)] + out[it] + out[minOf(it + 1, STEPS - 1)]) / 3f }
    }

    fun flatten(points: FloatArray) {
        val f = DoubleArray(TERMS)
        val mid = if (sternum.isEmpty()) null else breast(points)
        for (s in sides) {
            val surface = deep(points, s)
            val now = thickness(points, s, surface)
            val grown = ease((now - s.rest) / 0.008f)
            if (grown <= 0f) continue
            val kept = s.rest + (now - s.rest).coerceAtLeast(0f) * KEPT
            // bent over softly into its bound
            val slab = if (kept <= SLAB * 0.6f) kept else SLAB * (0.6f + 0.4f * tanh((kept / SLAB - 0.6f) / 0.4f))
            for (i in s.vertex.indices) {
                val v = s.vertex[i] * 3
                val x = points[v] * s.sign
                // towards the arm the muscle goes over into its tendon as it was
                val by = grown * s.through[i] * (1f - ease((s.across[i] - 0.145f) / 0.045f))
                if (by <= 0f) continue
                val share = shareDown(s.across[i], s.down[i]).coerceIn(0f, 1f)
                val thick = THINNEST + slab * BodyPectoral.curve(s.across[i].coerceAtLeast(0f), ACROSS_X, ACROSS) * BodyPectoral.curve(share, DOWN_X, DOWN)
                val turned = 0.12f + 0.80f * ease((s.across[i] - 0.05f) / 0.13f)
                val target = on(surface, x, points[v + 2], f) - thick / cos(turned).coerceAtLeast(0.6f)
                points[v + 1] += (target - points[v + 1]) * by
            }
            // beside the breastbone the chest rises from it gently, a shallow groove between the two halves
            if (mid != null) for (i in s.vertex.indices) {
                if (s.across[i] > 0.06f) continue
                val v = s.vertex[i] * 3
                val at = ((s.down[i] - STEP_LOW) / STEP).toInt().coerceIn(0, STEPS - 1)
                val most = mid[at] - 0.005f - 0.030f * ease((s.across[i] - 0.008f) / 0.050f)
                if (points[v + 1] < most) points[v + 1] += (most - points[v + 1]) * grown * ease((s.down[i] - 1.295f) / 0.045f)
            }
            // the upper end of the rectus lies flat on the ribs, under the chest
            for (p in s.rectus) {
                val v = p * 3
                val by = grown * ease((asset.positions[v + 2] - 1.195f) / 0.045f)
                if (by <= 0f) continue
                val most = on(surface, points[v] * s.sign, points[v + 2], f) - 0.003f
                if (points[v + 1] < most) points[v + 1] += (most - points[v + 1]) * by
            }
            val wider = ((now - slab).coerceAtLeast(0f) * 0.7f).coerceAtMost(0.014f)
            for (v in s.wings) {
                val x = points[v * 3] * s.sign
                val z = asset.positions[v * 3 + 2]
                points[v * 3] += s.sign * wider * ease((x - 0.07f) / 0.07f) * ease((z - 1.08f) / 0.14f) * ease((1.42f - z) / 0.08f)
            }
        }
    }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    private companion object {
        const val NEAR = 0.014f
        const val TERMS = 8

        /** The steps the breastbone is read in. */
        const val STEPS = 40
        const val STEP = 0.008f
        const val STEP_LOW = 1.16f

        /** What is kept of the thickness gained, the thickest the slab is and the least left of it at its borders, metres. */
        const val KEPT = 0.62f
        const val SLAB = 0.042f
        const val THINNEST = 0.003f

        /** The share of the thickness by the distance from the middle, and from the lower border to the collarbone. */
        val ACROSS_X = floatArrayOf(0f, 0.012f, 0.028f, 0.045f, 0.07f, 0.10f, 0.14f, 0.19f)
        val ACROSS = floatArrayOf(0.08f, 0.14f, 0.45f, 0.72f, 0.93f, 1f, 0.92f, 0.60f)
        val DOWN_X = floatArrayOf(0f, 0.10f, 0.22f, 0.34f, 0.46f, 0.62f, 0.82f, 1f)
        val DOWN = floatArrayOf(0.04f, 0.32f, 0.70f, 0.94f, 1f, 0.84f, 0.58f, 0.22f)
    }
}

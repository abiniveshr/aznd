package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The muscles of the upper arm as they lie in life, on the vertices of the model. The triceps has its long and lateral head ending on one flat tendon that runs
 * down to the point of the elbow, with the medial head showing beside it low down; the two heads of the biceps make one belly. Every vertex has a place along the
 * humerus, round it and through its muscle on the resting model, and is put back at that place in a form that goes by the size the muscle has now.
 */
internal class BodyUpperArm(private val asset: BodyAsset) {
    private val bones = Array(2) { side -> Bone(if (side == 0) "_left" else "_right") }

    /** The humerus of one side: the vertices its two ends are found by. */
    private inner class Bone(val side: String) {
        val high: IntArray
        val low: IntArray

        init {
            val p = asset.parts.first { it.name == "humerus$side" }
            val all = IntArray(p.vertexCount) { p.vertexStart + it }
            val top = all.maxOf { asset.positions[it * 3 + 2] }
            val foot = all.minOf { asset.positions[it * 3 + 2] }
            high = all.filter { asset.positions[it * 3 + 2] > top - 0.02f }.toIntArray()
            low = all.filter { asset.positions[it * 3 + 2] < foot + 0.035f }.toIntArray()
        }
    }

    /** The line of an upper arm, from the joint of the shoulder (0) to that of the elbow (1), and the two directions across it: to the back and to the outside. */
    class Axis(val start: FloatArray, val along: FloatArray, val length: Float, val back: FloatArray, val out: FloatArray) {
        /** How far along [p] lies (0), its angle from the back towards the outside (1) and its distance from the line (2), into [to]. */
        fun of(x: Float, y: Float, z: Float, to: FloatArray) {
            val dx = x - start[0]
            val dy = y - start[1]
            val dz = z - start[2]
            val on = dx * along[0] + dy * along[1] + dz * along[2]
            val a = dx * out[0] + dy * out[1] + dz * out[2]
            val b = dx * back[0] + dy * back[1] + dz * back[2]
            to[0] = on / length
            to[1] = atan2(a, b)
            to[2] = sqrt(max(0f, dx * dx + dy * dy + dz * dz - on * on))
        }

        fun put(points: FloatArray, v: Int, s: Float, angle: Float, r: Float, weight: Float) {
            val a = sin(angle) * r
            val b = cos(angle) * r
            for (k in 0..2) {
                val to = start[k] + along[k] * s * length + out[k] * a + back[k] * b
                points[v * 3 + k] += (to - points[v * 3 + k]) * weight
            }
        }
    }

    /** The point of the humerus of [side] at the share [s] of the arm, on the resting model. */
    fun on(side: Int, s: Float): FloatArray {
        val a = axis(asset.positions, side)
        return FloatArray(3) { a.start[it] + a.along[it] * a.length * s }
    }

    fun axis(points: FloatArray, side: Int): Axis {
        val bone = bones[side]
        fun mean(of: IntArray) = FloatArray(3) { k -> of.sumOf { points[it * 3 + k].toDouble() }.toFloat() / of.size }
        val top = mean(bone.high)
        val end = mean(bone.low)
        val u = unit(FloatArray(3) { end[it] - top[it] })
        val start = FloatArray(3) { top[it] + u[it] * 0.022f }
        val long = sqrt((0..2).sumOf { ((end[it] - start[it]) * (end[it] - start[it])).toDouble() }.toFloat())
        val back = unit(FloatArray(3) { (if (it == 1) 1f else 0f) - u[1] * u[it] })
        val out = floatArrayOf(u[1] * back[2] - u[2] * back[1], u[2] * back[0] - u[0] * back[2], u[0] * back[1] - u[1] * back[0])
        if (out[0] * (if (side == 0) 1f else -1f) < 0f) for (k in 0..2) out[k] = -out[k]
        return Axis(start, u, long, back, out)
    }

    private enum class Kind { LONG, LATERAL, MEDIAL, BICEPS_LONG, BICEPS_SHORT }

    /** One head on the resting model: per vertex its place along the arm, across the head (0 to 1) and through it (0 deepest, 1 surface). */
    private class Head(val kind: Kind, val side: Int, val vertex: IntArray, val s: FloatArray, val u: FloatArray, val depth: FloatArray)

    private val heads: List<Head> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val found = ArrayList<Head>()
        val rest = asset.positions
        for (side in 0..1) {
            val axis = axis(rest, side)
            val at = FloatArray(3)
            for (stem in listOf("triceps_brachii", "biceps_brachii")) {
                val part = asset.parts.firstOrNull { it.name == stem + bones[side].side } ?: continue
                val pieces = pieces(part)
                val triceps = stem == "triceps_brachii"
                val wrap = if (triceps) MIDDLE else FRONT
                class Piece(val vertex: IntArray, val angle: Float, val radius: Float)
                val of = pieces.sortedByDescending { it.size }.take(if (triceps) 3 else 2).map { piece ->
                    var turn = 0f
                    var radius = 0f
                    for (v in piece) {
                        axis.of(rest[v * 3], rest[v * 3 + 1], rest[v * 3 + 2], at)
                        turn += around(at[1], wrap)
                        radius += at[2]
                    }
                    Piece(piece, turn / piece.size, radius / piece.size)
                }
                if (of.size != if (triceps) 3 else 2) continue
                val named = if (triceps) {
                    val medial = of.minBy { it.radius }
                    val two = of.filter { it !== medial }.sortedBy { it.angle }
                    listOf(two[0] to Kind.LONG, two[1] to Kind.LATERAL, medial to Kind.MEDIAL)
                } else {
                    // seen from the front the outer head has the smaller angle
                    val two = of.sortedBy { it.angle }
                    listOf(two[0] to Kind.BICEPS_LONG, two[1] to Kind.BICEPS_SHORT)
                }
                for ((piece, kind) in named) found += place(kind, side, part, piece.vertex, axis, wrap)
            }
        }
        found
    }

    private fun place(kind: Kind, side: Int, part: BodyPart, vertex: IntArray, axis: Axis, wrap: Float): Head {
        val rest = asset.positions
        val mine = BooleanArray(part.vertexCount)
        for (v in vertex) mine[v - part.vertexStart] = true
        // points over the whole surface of the head
        var samples = FloatArray(0)
        var count = 0
        val at = FloatArray(3)
        val tri = asset.indices
        for (t in part.triStart until part.triStart + part.triCount) {
            val i = tri[t * 3]
            val j = tri[t * 3 + 1]
            val k = tri[t * 3 + 2]
            if (!mine[i - part.vertexStart]) continue
            for (f in 0..4) for (g in 0..4 - f) {
                val x = f / 4f
                val y = g / 4f
                val z = 1f - x - y
                axis.of(
                    rest[i * 3] * x + rest[j * 3] * y + rest[k * 3] * z,
                    rest[i * 3 + 1] * x + rest[j * 3 + 1] * y + rest[k * 3 + 1] * z,
                    rest[i * 3 + 2] * x + rest[j * 3 + 2] * y + rest[k * 3 + 2] * z, at
                )
                if (count * 3 + 3 > samples.size) samples = samples.copyOf(max(1024, samples.size * 2))
                samples[count * 3] = at[0]
                samples[count * 3 + 1] = around(at[1], wrap)
                samples[count * 3 + 2] = at[2]
                count++
            }
        }
        val s = FloatArray(vertex.size)
        val u = FloatArray(vertex.size)
        val depth = FloatArray(vertex.size)
        for ((n, v) in vertex.withIndex()) {
            axis.of(rest[v * 3], rest[v * 3 + 1], rest[v * 3 + 2], at)
            val here = at[0]
            val angle = around(at[1], wrap)
            val radius = at[2]
            var lo = angle
            var hi = angle
            for (i in 0 until count) if (abs(samples[i * 3] - here) < 0.045f) {
                lo = min(lo, samples[i * 3 + 1])
                hi = max(hi, samples[i * 3 + 1])
            }
            val wide = max(hi - lo, 0.1f)
            val across = ((angle - lo) / wide).coerceIn(0f, 1f)
            var deep = radius
            var far = radius
            for (i in 0 until count) if (abs(samples[i * 3] - here) < 0.045f && abs((samples[i * 3 + 1] - lo) / wide - across) < 0.12f) {
                deep = min(deep, samples[i * 3 + 2])
                far = max(far, samples[i * 3 + 2])
            }
            s[n] = here
            u[n] = across
            depth[n] = ((radius - deep) / max(far - deep, 0.004f)).coerceIn(0f, 1f)
        }
        return Head(kind, side, vertex, s, u, depth)
    }

    /** A part as one surface: the vertices at each of its places, its triangles by place, and the places next to each. */
    private class Surface(val at: List<IntArray>, val triangles: IntArray, val next: List<IntArray>)

    private val surfaces: List<Surface> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        asset.parts.filter { p -> SMOOTHED.any { p.name.startsWith(it) } }.map { part ->
            val place = HashMap<Triple<Int, Int, Int>, Int>()
            val of = IntArray(part.vertexCount) { i ->
                val o = (part.vertexStart + i) * 3
                place.getOrPut(Triple((asset.positions[o] * 5000f).toInt(), (asset.positions[o + 1] * 5000f).toInt(), (asset.positions[o + 2] * 5000f).toInt())) { place.size }
            }
            val at = (0 until part.vertexCount).groupBy { of[it] }
            val triangles = IntArray(part.triCount * 3) { of[asset.indices[part.triStart * 3 + it] - part.vertexStart] }
            val next = List(place.size) { HashSet<Int>() }
            for (t in 0 until part.triCount) for (k in 0..2) for (j in 1..2) next[triangles[t * 3 + k]] += triangles[t * 3 + (k + j) % 3]
            Surface(List(place.size) { n -> IntArray(at.getValue(n).size) { part.vertexStart + at.getValue(n)[it] } }, triangles, next.map { it.toIntArray() })
        }
    }

    /** Evens out [points] wherever two triangles of an upper-arm muscle have folded back on each other. */
    fun unfold(points: FloatArray) {
        for (s in surfaces) {
            val count = s.triangles.size / 3
            val normal = FloatArray(count * 3)
            val edges = HashMap<Long, Int>()
            val pairs = ArrayList<Int>()
            for (t in 0 until count) for (k in 0..2) {
                val a = s.triangles[t * 3 + k]
                val b = s.triangles[t * 3 + (k + 1) % 3]
                val key = min(a, b).toLong() * s.at.size + max(a, b)
                val other = edges.put(key, t)
                if (other != null) {
                    pairs += other
                    pairs += t
                }
            }
            repeat(UNFOLDS) {
                for (t in 0 until count) {
                    val a = s.at[s.triangles[t * 3]][0] * 3
                    val b = s.at[s.triangles[t * 3 + 1]][0] * 3
                    val c = s.at[s.triangles[t * 3 + 2]][0] * 3
                    val x = FloatArray(3) { points[b + it] - points[a + it] }
                    val y = FloatArray(3) { points[c + it] - points[a + it] }
                    val n = unit(floatArrayOf(x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]))
                    n.copyInto(normal, t * 3)
                }
                val folded = HashSet<Int>()
                for (i in pairs.indices step 2) {
                    val a = pairs[i] * 3
                    val b = pairs[i + 1] * 3
                    if (normal[a] * normal[b] + normal[a + 1] * normal[b + 1] + normal[a + 2] * normal[b + 2] < -0.5f) {
                        for (k in 0..2) {
                            folded += s.triangles[a + k]
                            folded += s.triangles[b + k]
                        }
                    }
                }
                if (folded.isEmpty()) return@repeat
                // the places round a fold go along, so that evening it out leaves no kink of its own
                for (n in folded.toList()) folded.addAll(s.next[n].asList())
                val moved = folded.associateWith { n ->
                    FloatArray(3) { k -> (points[s.at[n][0] * 3 + k] + s.next[n].sumOf { points[s.at[it][0] * 3 + k].toDouble() }.toFloat() / s.next[n].size) / 2f }
                }
                for ((n, to) in moved) for (v in s.at[n]) to.copyInto(points, v * 3)
            }
        }
    }

    /** The pieces of a part that hang together. */
    private fun pieces(part: BodyPart): List<IntArray> {
        val of = IntArray(part.vertexCount) { it }
        fun root(i: Int): Int {
            var a = i
            while (of[a] != a) {
                of[a] = of[of[a]]
                a = of[a]
            }
            return a
        }
        val tri = asset.indices
        for (t in part.triStart until part.triStart + part.triCount) for (k in 1..2) of[root(tri[t * 3 + k] - part.vertexStart)] = root(tri[t * 3] - part.vertexStart)
        val at = HashMap<Triple<Int, Int, Int>, Int>()
        for (i in 0 until part.vertexCount) {
            val o = (part.vertexStart + i) * 3
            val key = Triple((asset.positions[o] * 5000f).toInt(), (asset.positions[o + 1] * 5000f).toInt(), (asset.positions[o + 2] * 5000f).toInt())
            at.put(key, i)?.let { of[root(i)] = root(it) }
        }
        return (0 until part.vertexCount).groupBy { root(it) }.values.map { list -> IntArray(list.size) { part.vertexStart + list[it] } }
    }

    private class Spot(var angle: Float = 0f, var outer: Float = 0f, var inner: Float = 0f, var tendon: Float = 0f)

    /** The values of the sliders the shape of the triceps goes by. */
    private class Triceps(forms: MuscleFormShape, left: Boolean) {
        val distal = forms.value(MuscleForm.TRICEPS_DISTAL, left)
        val long = forms.value(MuscleForm.TRICEPS_LONG_HEAD, left)
        val lateral = forms.value(MuscleForm.TRICEPS_LATERAL_HEAD, left)
        val medial = forms.value(MuscleForm.TRICEPS_MEDIAL_HEAD, left)
        val split = forms.value(MuscleForm.TRICEPS_SPLIT, left)

        /** Where the tendon plate begins and where the two heads end on it, shares of the humerus. */
        val top = 0.53f + 0.09f * distal
        val longEnd = 0.81f + 0.11f * distal
        val lateralEnd = 0.77f + 0.11f * distal
    }

    /** How far out the flat tendon lies at [s], for heads that are [size] thick at their fullest. */
    private fun plate(s: Float, size: Float): Float {
        val share = curve(s, PLATE_S, PLATE_R)
        // the elbow under it does not grow as the muscle does
        val low = ease((s - 0.6f) / 0.3f)
        return share * (size + (size.pow(0.8f) * USUAL.pow(0.2f) - size) * low)
    }

    /** Half the width of the plate at [s], metres: narrow at the elbow, widest above the middle of its run and closing in an arch at its top. */
    private fun halfPlate(s: Float, size: Float, form: Triceps): Float {
        val widest = max(0.70f, form.top + 0.14f)
        val width = curve(s, floatArrayOf(form.top + 0.02f, form.top + 0.09f, widest, max(0.80f, widest + 0.05f), 0.89f, 0.99f), floatArrayOf(0f, 0.032f, 0.050f, 0.045f, 0.034f, 0.026f))
        return width / 2f * sqrt(max(1f, size / USUAL))
    }

    private fun triceps(kind: Kind, s: Float, u: Float, size: Float, form: Triceps, to: Spot) {
        val flatR = plate(s, size)
        val halfMetres = halfPlate(s, size, form)
        val half = halfMetres / flatR
        if (kind == Kind.MEDIAL) {
            val from = curve(s, floatArrayOf(0.2f, 0.45f, 0.7f, 0.9f, 1.05f), floatArrayOf(-70f, -95f, -112f, -102f, -60f)) * RAD
            val end = curve(s, floatArrayOf(0.2f, 0.45f, 0.7f, 0.9f, 1.05f), floatArrayOf(60f, 85f, 108f, 104f, 60f)) * RAD
            val angle = from + u * (end - from)
            val under = flatR - 0.0045f
            val much = 1f + 0.6f * form.medial
            val up = 0.06f * max(0f, form.medial)
            val bulge = size * (if (angle < MIDDLE) 0.22f else 0.20f) * much * bell((s - 0.80f + up) / 0.16f)
            var outer = under + ease((abs(angle - MIDDLE) - half) / (25f * RAD)) * (0.0045f + bulge)
            if (s < 0.5f) outer = min(outer, size * curve(s, floatArrayOf(0.2f, 0.3f, 0.4f, 0.5f), floatArrayOf(0.40f, 0.52f, 0.62f, 0.72f)))
            to.angle = angle
            to.outer = outer
            to.inner = min(0.30f * size, outer - 0.004f)
            to.tendon = 0f
            return
        }
        val long = kind == Kind.LONG
        var from: Float
        var until: Float
        val end: Float
        val peak: Float
        if (long) {
            from = curve(s, floatArrayOf(0f, 0.3f, 0.55f, 0.72f, 0.9f), floatArrayOf(-68f, -84f, -84f, -62f, -44f)) * RAD * (1f + 0.08f * form.long)
            until = MIDDLE + 3f * RAD
            from += (MIDDLE - half - from) * ease((s - form.longEnd + 0.04f) / 0.10f)
            end = form.longEnd
            peak = 0.48f
        } else {
            from = MIDDLE - 3f * RAD
            until = curve(s, floatArrayOf(0f, 0.3f, 0.5f, 0.62f, 0.75f), floatArrayOf(68f, 92f, 96f, 88f, 68f)) * RAD * (1f + 0.08f * form.lateral)
            until += (MIDDLE + half - until) * ease((s - form.lateralEnd + 0.08f) / 0.11f)
            // the lower border of the lateral head slants: it reaches lowest beside the tendon
            end = form.lateralEnd - 0.06f * ease(u)
            peak = 0.43f
        }
        from = min(from, MIDDLE - half)
        until = max(until, MIDDLE + half)
        val angle = from + u * (until - from)
        val flat = ease(1f - (abs(angle - MIDDLE) - half) / (10f * RAD)) * ease((s - form.top) / 0.08f)
        var belly = if (s < peak) size * (0.55f + 0.45f * ease((s - 0.08f) / (peak - 0.08f)))
        else flatR + (size - flatR) * (1f - ((s - peak) / (end - peak)).coerceIn(0f, 1f).pow(3f))
        belly = flatR + (belly - flatR) * (1f + 0.34f * (if (long) form.long else form.lateral))
        // the sides fall away from the crest of the belly
        val off = (angle - (if (long) MIDDLE - 33f * RAD else MIDDLE + 40f * RAD)) / (58f * RAD)
        belly *= 1f - 0.10f * min(off * off, 1.4f)
        // the two heads meet above the tendon, with a furrow between them as deep as asked
        belly *= 1f - (0.05f + 0.09f * max(0f, form.split)) * bell((angle - MIDDLE) / (11f * RAD))
        // the two sheets of the plate lie one a hair over the other
        val outer = belly + (flatR - belly) * flat - if (long) 0.0006f * flat else 0f
        val thin = max(flat, ease((s - end) / 0.06f))
        to.angle = angle
        to.outer = outer
        to.inner = outer - ((1f - thin) * max(outer - 0.30f * size, 0.008f) + thin * 0.0035f)
        // the tendon is as wide as the plate and no wider, with an edge of one centimetre that a line can be drawn along
        to.tendon = ease(0.5f - (abs(angle - MIDDLE) * flatR - halfMetres) / 0.010f) * ease((s - form.top - 0.02f) / 0.05f)
    }

    /**
     * The form of the triceps on the finished [skin] of a lean body: the two heads rise as ovals beside the flat tendon, with a shallow valley between them
     * above it. [rest] is the skin at rest, [out] its normals, [even] the skin smoothed, which the inner side above the elbow is taken towards.
     */
    fun carve(skin: FloatArray, points: FloatArray, rest: FloatArray, armed: FloatArray, out: FloatArray, even: FloatArray, forms: MuscleFormShape, percent: Float, woman: Boolean) {
        val lean = if (woman) percent - 8f else percent
        val show = curve(lean, floatArrayOf(10f, 15f, 20f), floatArrayOf(1f, 0.35f, 0f)) * if (woman) 0.6f else 1f
        val at = FloatArray(3)
        for (side in 0..1) {
            val axis = axis(points, side)
            val form = Triceps(forms, side == 0)
            for (v in armed.indices) {
                if (armed[v] <= 0.5f || (rest[v * 3] > 0f) != (side == 0)) continue
                axis.of(skin[v * 3], skin[v * 3 + 1], skin[v * 3 + 2], at)
                val s = at[0]
                val r = at[2]
                if (s < 0.15f || s > 1.15f || r > 0.16f) continue
                val angle = around(at[1], MIDDLE)
                // the folds of the inner side above the elbow are drawn smooth
                val inner = around(at[1], -110f * RAD)
                val calm = ease((s - 0.68f) / 0.10f) * ease((1.12f - s) / 0.08f) * ease((80f * RAD - abs(inner + 110f * RAD)) / (30f * RAD))
                if (calm > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * calm
                // the muscle tapers through its tendon to the elbow without a notch over it
                val taper = 0.0042f * bell((s - 0.84f) / 0.085f) * ease((150f * RAD - abs(angle - MIDDLE)) / (50f * RAD))
                for (k in v * 3 until v * 3 + 3) skin[k] += out[k] * taper
                if (show <= 0f) continue
                val off = (angle - MIDDLE) * r
                val half = halfPlate(s, USUAL * (r / 0.045f).coerceIn(1f, 1.8f), form)
                val beside = ease((abs(off) - half + 0.003f) / 0.016f)
                val outer = off > 0f
                // the outer head ends higher than the inner, and its border slants down to the tendon
                val end = if (outer) form.lateralEnd - 0.05f * ease((off - half) / 0.035f) else form.longEnd
                val reach = if (outer) 100f * RAD else 95f * RAD
                val head = beside * ease((end + 0.02f - s) / 0.065f) * ease((s - 0.18f) / 0.18f) * ease((reach - abs(angle - MIDDLE)) / (30f * RAD))
                val tendon = (1f - beside * ease((end + 0.02f - s) / 0.065f)) * ease((s - form.top + 0.04f) / 0.12f) * ease((1.02f - s) / 0.10f) * ease((half + 0.016f - abs(off)) / 0.016f)
                val valley = bell(off / 0.009f) * ease((s - 0.24f) / 0.12f) * ease((form.top + 0.06f - s) / 0.12f)
                val by = show * (head * (0.0026f + 0.0010f * bell((s - 0.56f) / 0.14f)) - 0.0020f * tendon - 0.0018f * valley)
                for (k in v * 3 until v * 3 + 3) skin[k] += out[k] * by
            }
        }
    }

    /** Gives the triceps and biceps of both arms in [points] their forms. */
    fun shape(points: FloatArray, forms: MuscleFormShape) {
        val at = FloatArray(3)
        val spot = Spot()
        for (side in 0..1) {
            val axis = axis(points, side)
            thickenBrachialis(points, side, axis)
            val mine = heads.filter { it.side == side }
            val radius = mine.map { FloatArray(it.vertex.size) }
            val height = mine.map { FloatArray(it.vertex.size) }
            for ((n, head) in mine.withIndex()) for ((i, v) in head.vertex.withIndex()) {
                axis.of(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], at)
                radius[n][i] = at[2]
                height[n][i] = at[0]
            }
            // how thick the two outer heads of the triceps are now
            var all = 0f
            var sum = 0f
            for ((n, head) in mine.withIndex()) if (head.kind == Kind.LONG || head.kind == Kind.LATERAL) {
                val near = head.vertex.indices.filter { head.s[it] > 0.22f && head.s[it] < 0.58f && head.depth[it] > 0.6f }.map { radius[n][it] }.sortedDescending()
                val top = near.take(max(1, near.size / 5))
                sum += top.sum()
                all += top.size
            }
            val size = if (all > 0f) sum / all else USUAL
            val triceps = Triceps(forms, side == 0)
            val apart = max(0f, forms.value(MuscleForm.BICEPS_SPLIT, side == 0))
            val biceps = mine.withIndex().filter { it.value.kind == Kind.BICEPS_LONG || it.value.kind == Kind.BICEPS_SHORT }
            val crest = biceps.associate { (n, head) -> head.kind to profile(head, height[n], radius[n], true) }
            val floor = biceps.associate { (n, head) -> head.kind to profile(head, height[n], radius[n], false) }
            for ((n, head) in mine.withIndex()) {
                for ((i, v) in head.vertex.withIndex()) {
                    val s = if (head.kind == Kind.BICEPS_LONG || head.kind == Kind.BICEPS_SHORT) height[n][i] else head.s[i]
                    val u = head.u[i]
                    if (head.kind == Kind.LONG || head.kind == Kind.LATERAL || head.kind == Kind.MEDIAL) {
                        val weight = ease((s - 0.10f) / 0.20f) * ease((1.09f - s) / 0.09f)
                        if (weight <= 0f) continue
                        triceps(head.kind, s, u, size, triceps, spot)
                        axis.put(points, v, s, spot.angle, spot.inner + head.depth[i] * (spot.outer - spot.inner), weight)
                    } else {
                        val weight = ease((s - 0.20f) / 0.18f) * ease((0.94f - s) / 0.10f)
                        if (weight <= 0f) continue
                        // one dome over both heads, each on its side of the middle
                        val half = curve(s, floatArrayOf(0.2f, 0.45f, 0.65f, 0.82f, 0.95f), floatArrayOf(50f, 66f, 62f, 40f, 26f)) * RAD
                        val long = head.kind == Kind.BICEPS_LONG
                        val angle = if (long) FRONT - half + u * (half + 4f * RAD) else FRONT - 4f * RAD + u * (half + 4f * RAD)
                        val l = read(crest[Kind.BICEPS_LONG], s)
                        val sh = read(crest[Kind.BICEPS_SHORT], s)
                        val share = ease((FRONT - angle) / (40f * RAD) + 0.5f)
                        val q = (angle - FRONT) / half
                        var outer = (sh + (l - sh) * share) * (1f - 0.13f * min(q * q, 1.3f))
                        outer *= 1f - 0.16f * apart * bell((angle - FRONT) / (9f * RAD))
                        val inner = min(read(floor[head.kind], s), outer - 0.004f)
                        outer = inner + (outer - inner) * BICEPS_BULK
                        axis.put(points, v, s, angle, inner + head.depth[i] * (outer - inner), weight)
                    }
                }
            }
        }
    }

    private fun thickenBrachialis(points: FloatArray, side: Int, axis: Axis) {
        val part = asset.parts.firstOrNull { it.name == "brachialis" + bones[side].side } ?: return
        val at = FloatArray(3)
        for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
            axis.of(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], at)
            val much = BRACHIALIS_BULK * ease((at[0] - 0.35f) / 0.20f) * ease((1.02f - at[0]) / 0.17f)
            if (much > 0f) axis.put(points, v, at[0], at[1], at[2] * (1f + much), 1f)
        }
    }

    /**
     * Draws the deltoid down over the heads of the triceps and the front of the arm as it lies in life: its borders come down from behind and from in front and
     * meet on the outer side of the arm, about half way down, so that the heads come out from under a V.
     */
    fun drape(points: FloatArray) {
        val at = FloatArray(3)
        for (side in 0..1) {
            val name = bones[side].side
            val axis = axis(points, side)
            val cap = asset.parts.filter { it.name == "deltoid_front$name" || it.name == "deltoid_side$name" || it.name == "deltoid_rear$name" }
            val triceps = asset.parts.firstOrNull { it.name == "triceps_brachii$name" } ?: continue
            // how far down the cap reaches at every angle round the arm, and how far out it and the triceps under it lie
            val reach = FloatArray(AROUND)
            val under = FloatArray(AROUND * DOWN)
            val over = FloatArray(AROUND * DOWN)
            fun bin(angle: Float) = (((angle / (2f * PI.toFloat()) + 1f) * AROUND).toInt()) % AROUND
            fun row(s: Float) = (s / DOWN_STEP).toInt()
            for (p in cap) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                axis.of(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], at)
                val b = bin(at[1])
                reach[b] = max(reach[b], at[0])
            }
            for (v in triceps.vertexStart until triceps.vertexStart + triceps.vertexCount) {
                axis.of(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], at)
                val r = row(at[0])
                if (r !in 0 until DOWN) continue
                val b = bin(at[1])
                for (k in -1..1) for (j in max(0, r - 1)..min(DOWN - 1, r + 1)) (j * AROUND + (b + k + AROUND) % AROUND).let { under[it] = max(under[it], at[2]) }
            }
            for (i in 0 until AROUND * 2) if (reach[i % AROUND] == 0f) reach[i % AROUND] = reach[(i + AROUND - 1) % AROUND]
            repeat(1) {
                val was = reach.copyOf()
                for (i in 0 until AROUND) reach[i] = 0.25f * was[(i + AROUND - 1) % AROUND] + 0.5f * was[i] + 0.25f * was[(i + 1) % AROUND]
            }
            class Moved(val v: Int, val s: Float, val angle: Float, val r: Float, val drawn: Float)
            val moved = ArrayList<Moved>()
            for (p in cap) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                axis.of(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], at)
                val degrees = around(at[1], 90f * RAD) / RAD
                // only the outer half of the arm has a border of the cap
                val mine = ease((degrees + 25f) / 35f) * ease((205f - degrees) / 35f)
                val border = TUBEROSITY - TUBEROSITY_RISE * min(1f, abs(degrees - 92f) / 95f).pow(1.2f)
                val h = (at[1] / (2f * PI.toFloat()) + 1f) * AROUND
                val i = h.toInt()
                val now = reach[i % AROUND] + (reach[(i + 1) % AROUND] - reach[i % AROUND]) * (h - i)
                if (now <= CAP_TOP + 0.05f) continue
                val part = ((at[0] - CAP_TOP) / (now - CAP_TOP)).coerceIn(0f, 1f)
                val drawn = max(0f, border - now) * mine * part.pow(1.3f)
                val s = at[0] + drawn
                moved += Moved(v, s, at[1], at[2], drawn)
                val r = row(s)
                if (r in 0 until DOWN) (r * AROUND + bin(at[1])).let { over[it] = max(over[it], at[2]) }
            }
            for (m in moved) {
                if (m.drawn <= 0.002f) continue
                val r = row(m.s)
                var lift = 0f
                if (r in 0 until DOWN) (r * AROUND + bin(m.angle)).let { if (under[it] > 0f) lift = max(0f, under[it] + OVER - over[it]) }
                axis.put(points, m.v, m.s, m.angle, m.r + lift * ease(m.drawn / 0.04f), 1f)
            }
        }
    }

    /** The farthest (or nearest) a head reaches from the bone along the arm, as it is now. */
    private fun profile(head: Head, height: FloatArray, radius: FloatArray, outer: Boolean): FloatArray {
        val out = FloatArray(STATIONS)
        for (k in 0 until STATIONS) {
            val s = k / (STATIONS - 1f) * REACH
            var sum = 0f
            var all = 0f
            for (i in head.vertex.indices) {
                if (if (outer) head.depth[i] < 0.6f else head.depth[i] > 0.4f) continue
                val w = bell((height[i] - s) / 0.05f) * (1e-3f + if (outer) head.depth[i] * head.depth[i] else (1f - head.depth[i]))
                sum += w * radius[i]
                all += w
            }
            out[k] = if (all > 1e-9f) sum / all else 0f
        }
        for (k in 1 until STATIONS) if (out[k] == 0f) out[k] = out[k - 1]
        for (k in STATIONS - 2 downTo 0) if (out[k] == 0f) out[k] = out[k + 1]
        return out
    }

    private fun read(x: FloatArray?, s: Float): Float {
        if (x == null) return USUAL
        val h = (s / REACH * (STATIONS - 1)).coerceIn(0f, STATIONS - 1.001f)
        val i = h.toInt()
        return x[i] + (x[i + 1] - x[i]) * (h - i)
    }

    /** Draws the tendon of the triceps into [out]. */
    fun tendon(out: FloatArray, forms: MuscleFormShape) {
        val spot = Spot()
        for (head in heads) {
            if (head.kind != Kind.LONG && head.kind != Kind.LATERAL) continue
            val form = Triceps(forms, head.side == 0)
            for ((i, v) in head.vertex.withIndex()) {
                triceps(head.kind, head.s[i], head.u[i], USUAL, form, spot)
                val w = ease((head.s[i] - 0.10f) / 0.20f) * ease((1.09f - head.s[i]) / 0.09f)
                out[v] += (spot.tendon - out[v]) * w
            }
        }
    }

    /**
     * Makes the muscles of each upper arm in [points] as round at its thickest as the tape asks: [round] metres on the left and on the right, without skin and fat.
     * All round the bone alike, running out towards the shoulder and the elbow.
     */
    fun fit(points: FloatArray, round: FloatArray) {
        for (side in 0..1) {
            val name = bones[side].side
            val axis = axis(points, side)
            val taped = asset.parts.filter { p -> TAPED.any { p.name == it + name } }
            var most = 0f
            for (level in LEVELS) most = max(most, girth(points, taped, axis, level))
            if (most <= 0f || round[side] <= 0f) continue
            val by = (round[side] / most).coerceIn(0.80f, 1.12f) - 1f
            val at = FloatArray(3)
            for (p in asset.parts) {
                if (!p.name.endsWith(name) || (TAPED.none { p.name == it + name } && !p.name.startsWith("deltoid"))) continue
                for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                    axis.of(points[v * 3], points[v * 3 + 1], points[v * 3 + 2], at)
                    val w = ease((at[0] - 0.08f) / 0.30f) * ease((1.0f - at[0]) / 0.25f)
                    if (w > 0f) axis.put(points, v, at[0], at[1], at[2] * (1f + by * w), 1f)
                }
            }
        }
    }

    /** The length of a taut tape round [parts] at the share [level] of the arm. */
    private fun girth(points: FloatArray, parts: List<BodyPart>, axis: Axis, level: Float): Float {
        val reach = FloatArray(DIRECTIONS) { -1f }
        val cosines = FloatArray(DIRECTIONS) { cos(2f * PI.toFloat() * it / DIRECTIONS) }
        val sines = FloatArray(DIRECTIONS) { sin(2f * PI.toFloat() * it / DIRECTIONS) }
        val s = FloatArray(3)
        val a = FloatArray(3)
        val b = FloatArray(3)
        val at = FloatArray(3)
        val tri = asset.indices
        for (part in parts) for (t in part.triStart until part.triStart + part.triCount) {
            for (k in 0..2) {
                val o = tri[t * 3 + k] * 3
                axis.of(points[o], points[o + 1], points[o + 2], at)
                s[k] = at[0] - level
                a[k] = sin(at[1]) * at[2]
                b[k] = cos(at[1]) * at[2]
            }
            for (k in 0..2) {
                val j = (k + 1) % 3
                if ((s[k] < 0f) == (s[j] < 0f)) continue
                val f = s[k] / (s[k] - s[j])
                val x = a[k] + (a[j] - a[k]) * f
                val y = b[k] + (b[j] - b[k]) * f
                for (d in 0 until DIRECTIONS) reach[d] = max(reach[d], x * cosines[d] + y * sines[d])
            }
        }
        if (reach.any { it < 0f }) return 0f
        return reach.sum() * 2f * PI.toFloat() / DIRECTIONS
    }

    private fun around(angle: Float, middle: Float): Float {
        var a = angle
        while (a < middle - PI.toFloat()) a += 2f * PI.toFloat()
        while (a > middle + PI.toFloat()) a -= 2f * PI.toFloat()
        return a
    }

    private fun unit(d: FloatArray): FloatArray {
        val l = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]).coerceAtLeast(1e-9f)
        for (k in 0..2) d[k] /= l
        return d
    }

    private fun curve(x: Float, xs: FloatArray, ys: FloatArray): Float {
        if (x <= xs[0]) return ys[0]
        for (i in 1 until xs.size) if (x <= xs[i]) return ys[i - 1] + (ys[i] - ys[i - 1]) * (x - xs[i - 1]) / (xs[i] - xs[i - 1])
        return ys[ys.size - 1]
    }

    private fun bell(t: Float): Float = exp(-t * t)

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    private companion object {
        const val RAD = (PI / 180.0).toFloat()

        /** The angle of the middle of the tendon of the triceps and of the front of the arm. */
        const val MIDDLE = 6f * RAD
        const val FRONT = 175f * RAD

        /** How thick the heads of the triceps of the resting model are, metres from the bone. */
        const val USUAL = 0.06f

        /** The bellies against those of the model: the front of the arm of the model has too much biceps and too little brachialis. */
        const val BICEPS_BULK = 0.80f
        const val BRACHIALIS_BULK = 0.20f

        /** How far out the plate lies against the thickness of the heads, along the arm. */
        val PLATE_S = floatArrayOf(0.3f, 0.5f, 0.62f, 0.75f, 0.9f, 1.0f, 1.1f)
        val PLATE_R = floatArrayOf(0.82f, 0.80f, 0.73f, 0.63f, 0.51f, 0.43f, 0.36f)

        val SMOOTHED = listOf("triceps_brachii", "biceps_brachii", "brachialis", "deltoid_front", "deltoid_side", "deltoid_rear")
        const val UNFOLDS = 4

        /** Where the deltoid ends on the humerus, how much higher its borders are behind and in front, and where it begins, shares of the bone. */
        const val TUBEROSITY = 0.50f
        const val TUBEROSITY_RISE = 0.27f
        const val CAP_TOP = 0.02f

        /** How far the cap stands over the triceps under it, metres, and the steps the two are compared in. */
        const val OVER = 0.004f
        const val AROUND = 24
        const val DOWN = 24
        const val DOWN_STEP = 0.033f

        const val STATIONS = 25
        const val REACH = 1.2f
        const val DIRECTIONS = 48

        val TAPED = listOf("biceps_brachii", "brachialis", "triceps_brachii", "coracobrachialis")
        val LEVELS = floatArrayOf(0.44f, 0.5f, 0.56f)
    }
}

package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyAsset
import com.ashrdev.aznd.ui.body3d.BodyDeformer
import com.ashrdev.aznd.ui.body3d.BodyPart
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyWork
import com.ashrdev.aznd.ui.body3d.DeformedBody
import com.ashrdev.aznd.ui.body3d.GearMesh
import com.ashrdev.aznd.ui.body3d.PartPca
import io.github.erkko68.filament.toBytes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Object space (Z up, the body faces -Y) to Filament world (Y up, the body faces +Z). */
internal fun toWorld(out: FloatArray, at: Int, x: Float, y: Float, z: Float) {
    out[at] = x
    out[at + 1] = z
    out[at + 2] = -y
}

/** Feature edges as vertex index pairs, part after part; [start] holds the first index of each part and the total. */
internal class BodyLines(val bytes: ByteArray, val start: IntArray)

/**
 * Everything of an asset the GPU needs that does not change with the body's shape: index buffers, texture
 * coordinates, the fibre attribute and the feature edges for the wireframe. Built once per asset, off the main thread.
 */
internal class BodyGpuGeometry(
    val triangleBytes: ByteArray,
    val uvBytes: ByteArray,
    /**
     * CUSTOM0, per vertex: (cos, sin, t, u) of the angle around the muscle's principal axis, the position along it and the position across its width.
     */
    val fibreBytes: ByteArray,
    /** CUSTOM1, per vertex: the smooth normal of the resting body in Filament world space, which the normal map is relative to. */
    val restNormalBytes: ByteArray,
    /** CUSTOM2, per vertex: the place across and along the muscle bundles (metres) and how fast the first grows over the surface, 0 where there are none. */
    val strandBytes: ByteArray,
    /** Evenly spaced stripes around each muscle, from its circumference. */
    val stripes: IntArray,
    /** Parts whose stripes run across their width instead of around their axis. */
    val ribbon: BooleanArray,
    lines: () -> BodyLines
) {
    /** The edges for the wireframe. Only that needs them and they take a while: ask for them off the main thread first. */
    val lines: BodyLines by lazy(LazyThreadSafetyMode.PUBLICATION) { lines() }

    private var smoothing: BodySmoothing? = null

    fun smoothing(asset: BodyAsset): BodySmoothing = smoothing ?: BodySmoothing(asset).also { smoothing = it }

    companion object {
        fun of(asset: BodyAsset): BodyGpuGeometry {
            val w = BodyGeometryWork(asset)
            return BodyGpuGeometry(
                asset.indices.toBytes(), (asset.uv ?: FloatArray(asset.vertexCount * 2)).toBytes(), w.fibre.toBytes(), w.restNormals().toBytes(),
                w.strands().toBytes(), w.stripes, w.ribbon
            ) { linesOf(asset) }
        }

        fun linesOf(asset: BodyAsset): BodyLines = BodyGeometryWork.lines(asset)
    }
}

private class BodyGeometryWork(private val asset: BodyAsset) {
    val stripes = IntArray(asset.parts.size)
    val ribbon = BooleanArray(asset.parts.size)
    val fibre = FloatArray(asset.vertexCount * 4).also { principalFibres(it) }

    fun restNormals(): FloatArray {
        val n = BodyDeformer.smoothNormals(asset, asset.positions, BodyDeformer.weldGroups(asset))
        val out = FloatArray(asset.vertexCount * 4)
        for (v in 0 until asset.vertexCount) toWorld(out, v * 4, n[v * 3], n[v * 3 + 1], n[v * 3 + 2])
        return out
    }

    fun strands(): FloatArray {
        val out = FloatArray(asset.vertexCount * 3)
        val s = asset.extra?.strands ?: return out
        val pitch = asset.extra.fibrePitch
        for (part in asset.parts) {
            if (part.isBone) continue
            for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                out[v * 3] = s[v * 2]
                out[v * 3 + 1] = s[v * 2 + 1]
                out[v * 3 + 2] = (pitch?.get(v) ?: 1f).coerceIn(0.1f, 6.5f)
            }
        }
        return out
    }

    private fun principalFibres(fibre: FloatArray) {
        val parts = asset.parts
        val pos = asset.positions
        for ((pi, part) in parts.withIndex()) {
            if (part.isBone || part.vertexCount == 0) continue
            val axes = PartPca.of(asset, part)
            val a = axes.major
            val b = axes.minor
            val c = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
            var lo = Float.MAX_VALUE
            var hi = -Float.MAX_VALUE
            var uLo = Float.MAX_VALUE
            var uHi = -Float.MAX_VALUE
            var radius = 0f
            var v1 = 0f
            var v2 = 0f
            var v3 = 0f
            val from = part.vertexStart
            val to = from + part.vertexCount
            for (v in from until to) {
                val x = pos[v * 3] - axes.centre[0]
                val y = pos[v * 3 + 1] - axes.centre[1]
                val z = pos[v * 3 + 2] - axes.centre[2]
                val t = x * a[0] + y * a[1] + z * a[2]
                val u = x * b[0] + y * b[1] + z * b[2]
                val w = x * c[0] + y * c[1] + z * c[2]
                fibre[v * 4] = u
                fibre[v * 4 + 1] = w
                fibre[v * 4 + 2] = t
                if (t < lo) lo = t
                if (t > hi) hi = t
                if (u < uLo) uLo = u
                if (u > uHi) uHi = u
                radius += hypot(u, w)
                v1 += t * t
                v2 += u * u
                v3 += w * w
            }
            val span = (hi - lo).coerceAtLeast(1e-6f)
            val width = (uHi - uLo).coerceAtLeast(1e-6f)
            val tube = v1 > TUBE_ELONGATION * v2 && v3 > TUBE_ROUNDNESS * v2
            ribbon[pi] = !tube
            for (v in from until to) {
                val u = fibre[v * 4]
                val w = fibre[v * 4 + 1]
                val r = hypot(u, w)
                if (r > 1e-6f) {
                    fibre[v * 4] = u / r
                    fibre[v * 4 + 1] = w / r
                } else {
                    fibre[v * 4] = 1f
                    fibre[v * 4 + 1] = 0f
                }
                fibre[v * 4 + 2] = (fibre[v * 4 + 2] - lo) / span
                fibre[v * 4 + 3] = (u - uLo) / width
            }
            val length = if (tube) (2.0 * PI * radius / part.vertexCount).toFloat() else width
            stripes[pi] = (length / STRIPE_SPACING).roundToInt().coerceIn(MIN_STRIPES, MAX_STRIPES)
        }
    }

    companion object {
        const val STRIPE_SPACING = 0.009f

        const val TUBE_ELONGATION = 3f
        const val TUBE_ROUNDNESS = 0.35f
        const val MIN_STRIPES = 4
        const val MAX_STRIPES = 64
        const val FEATURE_ANGLE_DEG = 12.0

        fun lines(asset: BodyAsset): BodyLines {
            val parts = asset.parts
            val pos = asset.positions
            val edges = asset.edges
            val idx = asset.indices
            val keep = IntArray(edges.count * 2)
            val start = IntArray(parts.size + 1)
            var n = 0
            val limit = cos(FEATURE_ANGLE_DEG * PI / 180.0).toFloat()
            val n0 = FloatArray(3)
            val n1 = FloatArray(3)
            for (p in parts.indices) {
                start[p] = n
                for (e in edges.partStart[p] until edges.partStart[p + 1]) {
                    val t1 = edges.t1[e]
                    var feature = t1 < 0
                    if (!feature) {
                        triangleNormal(pos, idx, edges.t0[e], n0)
                        triangleNormal(pos, idx, t1, n1)
                        feature = n0[0] * n1[0] + n0[1] * n1[1] + n0[2] * n1[2] < limit
                    }
                    if (feature) {
                        keep[n++] = edges.a[e]
                        keep[n++] = edges.b[e]
                    }
                }
            }
            start[parts.size] = n
            return BodyLines(keep.copyOf(n).toBytes(), start)
        }

        private fun triangleNormal(pos: FloatArray, idx: IntArray, t: Int, out: FloatArray) {
            val a = idx[t * 3] * 3
            val b = idx[t * 3 + 1] * 3
            val c = idx[t * 3 + 2] * 3
            val ux = pos[b] - pos[a]
            val uy = pos[b + 1] - pos[a + 1]
            val uz = pos[b + 2] - pos[a + 2]
            val vx = pos[c] - pos[a]
            val vy = pos[c + 1] - pos[a + 1]
            val vz = pos[c + 2] - pos[a + 2]
            val x = uy * vz - uz * vy
            val y = uz * vx - ux * vz
            val z = ux * vy - uy * vx
            val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-12f)
            out[0] = x / l
            out[1] = y / l
            out[2] = z / l
        }
    }
}

/** The shape-dependent buffers of one [DeformedBody], in Filament world space: positions, tangent frames and a box per part. */
internal class BodyGpuFrame(
    val body: DeformedBody,
    val positionBytes: ByteArray,
    val tangentBytes: ByteArray,
    /** CUSTOM3, per vertex: how much is tendon. */
    val tendonBytes: ByteArray,
    /** Per part: centre x, y, z and half extent x, y, z. */
    val boxes: FloatArray,
    plain: (() -> ByteArray)? = null
) {
    /** The shape it was worked out for and the draft in the same shape, for [BodyCarrier]; null while they are not known. */
    var shape: BodyShape? = null
    var draft: DeformedBody? = null

    /** The finished figure this one was carried on from, null for a finished one. */
    var base: BodyGpuFrame? = null

    /** What a body in a pose holds or lies on. */
    var gear: GearMesh? = null

    /** The tangent frames for the plain look, see [BodySmoothing]. They take a moment: ask for them off the main thread first. */
    val plainTangentBytes: ByteArray by lazy(LazyThreadSafetyMode.PUBLICATION) { plain?.invoke() ?: body.asset.gpuGeometry.smoothing(body.asset).tangents(tangentBytes) }

    companion object {
        /** Safe off the main thread. */
        fun build(body: DeformedBody): BodyGpuFrame {
            val asset = body.asset
            asset.gpuGeometry
            val n = asset.vertexCount
            val pos = FloatArray(n * 3)
            val quats = ShortArray(n * 4)
            BodyWork.ranges(n) { from, to ->
                for (v in from until to) {
                    toWorld(pos, v * 3, body.positions[v * 3], body.positions[v * 3 + 1], body.positions[v * 3 + 2])
                    tangentFrame(quats, v, body.normals[v * 3], body.normals[v * 3 + 2], -body.normals[v * 3 + 1])
                }
            }
            return BodyGpuFrame(body, pos.toBytes(), quats.toBytes(), (body.tendon ?: FloatArray(n)).toBytes(), boxesOf(asset.parts, pos))
        }

        /** The box of each of [parts] around its vertices, which are at [pos] in the world of the GPU. */
        fun boxesOf(parts: List<BodyPart>, pos: FloatArray): FloatArray {
            val boxes = FloatArray(parts.size * 6)
            for ((i, part) in parts.withIndex()) {
                var x0 = Float.MAX_VALUE
                var y0 = Float.MAX_VALUE
                var z0 = Float.MAX_VALUE
                var x1 = -Float.MAX_VALUE
                var y1 = -Float.MAX_VALUE
                var z1 = -Float.MAX_VALUE
                for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                    val x = pos[v * 3]
                    val y = pos[v * 3 + 1]
                    val z = pos[v * 3 + 2]
                    if (x < x0) x0 = x
                    if (y < y0) y0 = y
                    if (z < z0) z0 = z
                    if (x > x1) x1 = x
                    if (y > y1) y1 = y
                    if (z > z1) z1 = z
                }
                if (part.vertexCount == 0) {
                    x0 = 0f; y0 = 0f; z0 = 0f; x1 = 0f; y1 = 0f; z1 = 0f
                }
                boxes[i * 6] = (x0 + x1) * 0.5f
                boxes[i * 6 + 1] = (y0 + y1) * 0.5f
                boxes[i * 6 + 2] = (z0 + z1) * 0.5f
                boxes[i * 6 + 3] = (x1 - x0) * 0.5f + BOX_PAD
                boxes[i * 6 + 4] = (y1 - y0) * 0.5f + BOX_PAD
                boxes[i * 6 + 5] = (z1 - z0) * 0.5f + BOX_PAD
            }
            return boxes
        }

        const val BOX_PAD = 0.01f
    }
}

/** Puts the turn that takes +Z to the normal ([x], [y], [z]) at vertex [v]; which way the other two axes point does not matter, nothing reads them. */
internal fun tangentFrame(quats: ShortArray, v: Int, x: Float, y: Float, z: Float) {
    var qx = -y
    var qy = x
    var qw = 1f + z
    if (qw < 1e-3f) {
        qx = 1f
        qy = 0f
        qw = 1e-3f
    }
    val s = 32767f / sqrt(qx * qx + qy * qy + qw * qw)
    quats[v * 4] = (qx * s).roundToInt().toShort()
    quats[v * 4 + 1] = (qy * s).roundToInt().toShort()
    quats[v * 4 + 3] = (qw * s).roundToInt().coerceAtLeast(1).toShort()
}

/**
 * Takes the fine grooves in the surface of the model out of its light. No point of the body moves: only the normals are evened out, over about [REACH], and
 * less and less towards neighbours that face elsewhere, so that the furrows between muscles and their heads stay as clear as they are.
 */
internal class BodySmoothing(asset: BodyAsset) {
    private val place = BodyDeformer.weldGroups(asset)
    private val count = (place.maxOrNull() ?: -1) + 1
    private val start = IntArray(count + 1)
    private val neighbour: IntArray
    private val first = IntArray(count) { -1 }
    private val rounds: Int

    init {
        val idx = asset.indices
        for (v in place.indices) if (first[place[v]] < 0) first[place[v]] = v
        for (i in idx) start[place[i] + 1] += 2
        for (p in 0 until count) start[p + 1] += start[p]
        neighbour = IntArray(start[count])
        val at = start.copyOf()
        var length = 0.0
        for (t in 0 until idx.size / 3) for (k in 0 until 3) {
            val a = place[idx[t * 3 + k]]
            val b = idx[t * 3 + (k + 1) % 3]
            neighbour[at[a]++] = place[b]
            neighbour[at[a]++] = place[idx[t * 3 + (k + 2) % 3]]
            if (k == 0) {
                val p = asset.positions
                val f = first[a]
                length += hypot(hypot(p[f * 3] - p[b * 3], p[f * 3 + 1] - p[b * 3 + 1]), p[f * 3 + 2] - p[b * 3 + 2])
            }
        }
        val edge = (length / (idx.size / 3).coerceAtLeast(1)).toFloat().coerceAtLeast(1e-4f)
        rounds = ((REACH / edge) * (REACH / edge)).roundToInt().coerceIn(1, MOST_ROUNDS)
    }

    /** The even version of the tangent frames [bytes]. */
    fun tangents(bytes: ByteArray): ByteArray {
        fun q(v: Int, k: Int): Float = ((bytes[v * 8 + k * 2].toInt() and 0xFF) or (bytes[v * 8 + k * 2 + 1].toInt() shl 8)).toShort() / 32767f
        var from = FloatArray(count * 3)
        BodyWork.ranges(count) { a, b ->
            for (p in a until b) {
                val v = first[p]
                if (v < 0) continue
                val x = q(v, 0)
                val y = q(v, 1)
                val w = q(v, 3)
                from[p * 3] = 2f * w * y
                from[p * 3 + 1] = -2f * w * x
                from[p * 3 + 2] = 1f - 2f * (x * x + y * y)
            }
        }
        var to = FloatArray(count * 3)
        repeat(rounds) {
            val old = from
            val new = to
            BodyWork.ranges(count) { a, b ->
                for (p in a until b) {
                    val nx = old[p * 3]
                    val ny = old[p * 3 + 1]
                    val nz = old[p * 3 + 2]
                    var x = nx
                    var y = ny
                    var z = nz
                    for (i in start[p] until start[p + 1]) {
                        val o = neighbour[i] * 3
                        val w = (old[o] * nx + old[o + 1] * ny + old[o + 2] * nz - APART) / (1f - APART)
                        if (w <= 0f) continue
                        x += w * old[o]
                        y += w * old[o + 1]
                        z += w * old[o + 2]
                    }
                    val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-9f)
                    new[p * 3] = x / l
                    new[p * 3 + 1] = y / l
                    new[p * 3 + 2] = z / l
                }
            }
            from = new
            to = old
        }
        val quats = ShortArray(place.size * 4)
        val even = from
        BodyWork.ranges(place.size) { a, b -> for (v in a until b) tangentFrame(quats, v, even[place[v] * 3], even[place[v] * 3 + 1], even[place[v] * 3 + 2]) }
        return quats.toBytes()
    }

    private companion object {
        /** metres */
        const val REACH = 0.008f
        const val MOST_ROUNDS = 14

        /** the cosine between two normals from which on they have nothing to do with each other */
        const val APART = 0.55f
    }
}

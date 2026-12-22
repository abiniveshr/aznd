package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyAsset
import com.ashrdev.aznd.ui.body3d.BodyDeformer
import com.ashrdev.aznd.ui.body3d.DeformedBody
import com.ashrdev.aznd.ui.body3d.PartPca
import io.github.erkko68.filament.SurfaceOrientation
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

/**
 * Everything of an asset the GPU needs that does not change with the body's shape: index buffers, texture
 * coordinates, the fibre attribute and the feature edges for the wireframe. Built once per asset, off the main thread.
 */
internal class BodyGpuGeometry(val asset: BodyAsset) {
    val triangleBytes: ByteArray = asset.indices.toBytes()

    val uvBytes: ByteArray = (asset.uv ?: FloatArray(asset.vertexCount * 2)).toBytes()

    /**
     * CUSTOM0, per vertex: (cos, sin, t, u) of the angle around the muscle's principal axis, the position along it and the position across its width.
     */
    val fibreBytes: ByteArray

    /** CUSTOM1, per vertex: the smooth normal of the resting body in Filament world space, which the normal map is relative to. */
    val restNormalBytes: ByteArray

    /** CUSTOM2, per vertex: which fibre of the muscle it lies on (two coordinates in metres) and the place along it (metres). */
    val strandBytes: ByteArray

    /** Evenly spaced stripes around each muscle, from its circumference . */
    val stripes: IntArray

    /** Parts whose stripes run across their width instead of around their axis . */
    val ribbon: BooleanArray

    /** Feature edges as vertex index pairs, part after part; [lineStart] holds the first index of each part and the total. */
    val lineBytes: ByteArray
    val lineStart: IntArray

    init {
        val parts = asset.parts
        val pos = asset.positions
        val vc = asset.vertexCount
        val fibre = FloatArray(vc * 4)
        stripes = IntArray(parts.size)
        ribbon = BooleanArray(parts.size)
        principalFibres(fibre)
        fibreBytes = fibre.toBytes()
        restNormalBytes = restNormals().toBytes()
        strandBytes = strands().toBytes()

        val edges = asset.edges
        val idx = asset.indices
        val keep = IntArray(edges.count * 2)
        lineStart = IntArray(parts.size + 1)
        var n = 0
        val limit = cos(FEATURE_ANGLE_DEG * PI / 180.0).toFloat()
        val n0 = FloatArray(3)
        val n1 = FloatArray(3)
        for (p in parts.indices) {
            lineStart[p] = n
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
        lineStart[parts.size] = n
        lineBytes = keep.copyOf(n).toBytes()
    }

    private fun restNormals(): FloatArray {
        val n = BodyDeformer.smoothNormals(asset, asset.positions, BodyDeformer.weldGroups(asset))
        val out = FloatArray(asset.vertexCount * 4)
        for (v in 0 until asset.vertexCount) toWorld(out, v * 4, n[v * 3], n[v * 3 + 1], n[v * 3 + 2])
        return out
    }

    private fun strands(): FloatArray {
        val out = FloatArray(asset.vertexCount * 3)
        val s = asset.extra?.strands ?: return out
        val t = asset.extra.insertionT
        for (v in 0 until asset.vertexCount) {
            out[v * 3] = s[v * 2]
            out[v * 3 + 1] = s[v * 2 + 1]
            out[v * 3 + 2] = (t?.get(v) ?: 0f) * FIBRE_LENGTH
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

    companion object {
        const val STRIPE_SPACING = 0.009f

        const val TUBE_ELONGATION = 3f
        const val TUBE_ROUNDNESS = 0.35f
        const val MIN_STRIPES = 4
        const val MAX_STRIPES = 64
        /** metres a muscle counts as long when its strands vary along it */
        const val FIBRE_LENGTH = 0.25f
        const val FEATURE_ANGLE_DEG = 12.0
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
    val boxes: FloatArray
) {
    companion object {
        /** Needs the Filament natives to be loaded ([SurfaceOrientation] lives there); safe off the main thread. */
        fun build(body: DeformedBody): BodyGpuFrame {
            val asset = body.asset
            asset.gpuGeometry
            val n = asset.vertexCount
            val pos = FloatArray(n * 3)
            val nor = FloatArray(n * 3)
            for (v in 0 until n) {
                toWorld(pos, v * 3, body.positions[v * 3], body.positions[v * 3 + 1], body.positions[v * 3 + 2])
                toWorld(nor, v * 3, body.normals[v * 3], body.normals[v * 3 + 1], body.normals[v * 3 + 2])
            }
            val uv = asset.uv ?: FloatArray(n * 2)
            val builder = SurfaceOrientation.Builder().vertexCount(n).normals(nor).positions(pos)
                .triangleCount(asset.triCount).triangles(asset.indices)
            if (asset.uv != null) builder.uvs(uv)
            val orientation = checkNotNull(builder.build()) { "surface orientation failed" }
            val quats = ShortArray(n * 4)
            orientation.getQuats(quats, n)
            orientation.destroy()

            val boxes = FloatArray(asset.parts.size * 6)
            for ((i, part) in asset.parts.withIndex()) {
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
            return BodyGpuFrame(body, pos.toBytes(), quats.toBytes(), (body.tendon ?: FloatArray(n)).toBytes(), boxes)
        }

        private const val BOX_PAD = 0.01f
    }
}

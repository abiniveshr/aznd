package com.ashrdev.aznd.ui.body3d

import kotlin.math.sqrt

/** Centre and the two longest principal axes (unit vectors) of the rest vertices of one part. */
internal class PartAxes(val centre: FloatArray, val major: FloatArray, val minor: FloatArray)

internal object PartPca {
    fun of(asset: BodyAsset, part: BodyPart): PartAxes {
        val pos = asset.positions
        val from = part.vertexStart
        val to = from + part.vertexCount
        val n = part.vertexCount.coerceAtLeast(1)
        var cx = 0.0
        var cy = 0.0
        var cz = 0.0
        for (v in from until to) {
            cx += pos[v * 3]
            cy += pos[v * 3 + 1]
            cz += pos[v * 3 + 2]
        }
        cx /= n
        cy /= n
        cz /= n
        val m = DoubleArray(9)
        for (v in from until to) {
            val x = pos[v * 3] - cx
            val y = pos[v * 3 + 1] - cy
            val z = pos[v * 3 + 2] - cz
            m[0] += x * x
            m[1] += x * y
            m[2] += x * z
            m[4] += y * y
            m[5] += y * z
            m[8] += z * z
        }
        m[3] = m[1]
        m[6] = m[2]
        m[7] = m[5]
        val major = dominant(m)
        val lambda = rayleigh(m, major)
        for (r in 0 until 3) for (c in 0 until 3) m[r * 3 + c] -= lambda * major[r] * major[c]
        val minor = dominant(m)
        return PartAxes(
            floatArrayOf(cx.toFloat(), cy.toFloat(), cz.toFloat()),
            floatArrayOf(major[0].toFloat(), major[1].toFloat(), major[2].toFloat()),
            floatArrayOf(minor[0].toFloat(), minor[1].toFloat(), minor[2].toFloat())
        )
    }

    private fun dominant(m: DoubleArray): DoubleArray {
        var x = 1.0
        var y = 0.7
        var z = 0.4
        repeat(40) {
            val nx = m[0] * x + m[1] * y + m[2] * z
            val ny = m[3] * x + m[4] * y + m[5] * z
            val nz = m[6] * x + m[7] * y + m[8] * z
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len < 1e-18) return doubleArrayOf(x, y, z)
            x = nx / len
            y = ny / len
            z = nz / len
        }
        return doubleArrayOf(x, y, z)
    }

    private fun rayleigh(m: DoubleArray, v: DoubleArray): Double {
        var s = 0.0
        for (r in 0 until 3) for (c in 0 until 3) s += v[r] * m[r * 3 + c] * v[c]
        return s
    }
}

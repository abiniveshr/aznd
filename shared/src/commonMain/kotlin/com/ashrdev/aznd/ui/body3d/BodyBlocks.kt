package com.ashrdev.aznd.ui.body3d

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * A body built of cubes. Every cube knows the vertex of the skin that lies next to its middle, and whether it is hair; only sides that can be seen from
 * outside are there, four corners each.
 */
internal class BodyBlocks(
    val size: Float,
    /** For every side: which way it faces (0 to 5: right, left, back, front, up, down), the vertex its cube belongs to, and the kind of the cube. */
    val facing: ByteArray, val source: IntArray, val kind: ByteArray, val number: FloatArray,
    val corners: FloatArray,
    /** How much of the sky every corner sees, 0 to 1. */
    val open: FloatArray
) {
    val count: Int get() = source.size

    companion object {
        const val SKIN: Byte = 0
        const val HAIR: Byte = 1

        /** Cuts [positions] of the skin, and the hair in [locks], into cubes of [size] metres. */
        fun of(positions: FloatArray, triangles: IntArray, locks: HairLocks?, size: Float, cloth: (Int) -> Boolean): BodyBlocks {
            val low = FloatArray(3) { Float.MAX_VALUE }
            val high = FloatArray(3) { -Float.MAX_VALUE }
            fun stretch(p: FloatArray) {
                for (i in p.indices) {
                    low[i % 3] = min(low[i % 3], p[i])
                    high[i % 3] = max(high[i % 3], p[i])
                }
            }
            stretch(positions)
            locks?.let { stretch(it.positions) }
            // the middle of the body lies on the edge between two cubes, so that both sides are the same
            val from = FloatArray(3) { k -> if (k == 0) -(floor(max(-low[0], high[0]) / size) + 3f) * size else low[k] - 2f * size }
            val nx = (-from[0] * 2f / size + 0.5f).toInt()
            val ny = ((high[1] - from[1]) / size).toInt() + 4
            val nz = ((high[2] - from[2]) / size).toInt() + 4
            val cells = IntArray(nx * ny * nz) { -1 }
            val near = FloatArray(cells.size) { Float.MAX_VALUE }
            val kinds = ByteArray(cells.size)
            fun cell(x: Float, y: Float, z: Float): Int {
                val i = ((x - from[0]) / size).toInt().coerceIn(1, nx - 2)
                val j = ((y - from[1]) / size).toInt().coerceIn(1, ny - 2)
                val k = ((z - from[2]) / size).toInt().coerceIn(1, nz - 2)
                return (k * ny + j) * nx + i
            }
            fun off(c: Int, x: Float, y: Float, z: Float): Float {
                val dx = from[0] + (c % nx + 0.5f) * size - x
                val dy = from[1] + (c / nx % ny + 0.5f) * size - y
                val dz = from[2] + (c / nx / ny + 0.5f) * size - z
                return dx * dx + dy * dy + dz * dz
            }
            fun put(x: Float, y: Float, z: Float, v: Int) {
                val c = cell(x, y, z)
                // a cube with a thread of the clothes in it is one of the clothes, so that a hem is straight
                val d = off(c, x, y, z) * if (cloth(v)) 0.05f else 1f
                if (d < near[c]) {
                    near[c] = d
                    cells[c] = v
                }
            }
            for (i in 0 until triangles.size / 3) {
                val a = triangles[i * 3]
                val b = triangles[i * 3 + 1]
                val c = triangles[i * 3 + 2]
                var mx = 0f
                var my = 0f
                var mz = 0f
                for (v in intArrayOf(a, b, c)) {
                    put(positions[v * 3], positions[v * 3 + 1], positions[v * 3 + 2], v)
                    mx += positions[v * 3] / 3f
                    my += positions[v * 3 + 1] / 3f
                    mz += positions[v * 3 + 2] / 3f
                }
                put(mx, my, mz, a)
            }
            if (locks != null) {
                val filled = IntArray(cells.size)
                for (i in 0 until locks.count) if (locks.across[i * 2 + 1] in 0.05f..0.85f) {
                    val c = cell(locks.positions[i * 3], locks.positions[i * 3 + 1], locks.positions[i * 3 + 2])
                    if (++filled[c] == HAIRS) {
                        if (cells[c] < 0) cells[c] = 0
                        kinds[c] = HAIR
                    }
                }
            }
            // what can be reached from outside
            val outside = BooleanArray(cells.size)
            val queue = IntArray(cells.size)
            var head = 0
            var tail = 0
            queue[tail++] = 0
            outside[0] = true
            val steps = intArrayOf(1, -1, nx, -nx, nx * ny, -nx * ny)
            while (head < tail) {
                val c = queue[head++]
                val i = c % nx
                val j = c / nx % ny
                val k = c / nx / ny
                for (d in 0..5) {
                    if (d == 0 && i == nx - 1 || d == 1 && i == 0 || d == 2 && j == ny - 1 || d == 3 && j == 0 || d == 4 && k == nz - 1 || d == 5 && k == 0) continue
                    val o = c + steps[d]
                    if (!outside[o] && cells[o] < 0) {
                        outside[o] = true
                        queue[tail++] = o
                    }
                }
            }
            var sides = 0
            for (c in cells.indices) if (cells[c] >= 0) for (d in 0..5) if (outside[c + steps[d]]) sides++
            val facing = ByteArray(sides)
            val source = IntArray(sides)
            val kind = ByteArray(sides)
            val number = FloatArray(sides)
            val corners = FloatArray(sides * 12)
            val open = FloatArray(sides * 4)
            var s = 0
            for (c in cells.indices) if (cells[c] >= 0) for (d in 0..5) {
                val o = c + steps[d]
                if (!outside[o]) continue
                facing[s] = d.toByte()
                source[s] = cells[c]
                kind[s] = kinds[c]
                number[s] = ((c * 7919L + 104729L) % 9973L) / 9973f
                val at = intArrayOf(c % nx, c / nx % ny, c / nx / ny)
                val axis = d / 2
                val one = (axis + 1) % 3
                val two = (axis + 2) % 3
                val strides = intArrayOf(1, nx, nx * ny)
                for (k in 0..3) {
                    val u = if (k == 1 || k == 2) 1 else 0
                    val v = if (k >= 2) 1 else 0
                    val p = s * 12 + k * 3
                    corners[p + axis] = from[axis] + (at[axis] + if (d % 2 == 0) 1 else 0) * size
                    corners[p + one] = from[one] + (at[one] + u) * size
                    corners[p + two] = from[two] + (at[two] + v) * size
                    // cubes that stand beside the corner on this side take light from it
                    val su = strides[one] * (2 * u - 1)
                    val sv = strides[two] * (2 * v - 1)
                    val a = cells[o + su] >= 0
                    val b = cells[o + sv] >= 0
                    val e = cells[o + su + sv] >= 0
                    open[s * 4 + k] = if (a && b) 0f else 1f - ((if (a) 1 else 0) + (if (b) 1 else 0) + if (e) 1 else 0) / 3f
                }
                s++
            }
            return BodyBlocks(size, facing, source, kind, number, corners, open)
        }

        private const val HAIRS = 6
    }
}

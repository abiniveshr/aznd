package com.ashrdev.aznd.ui.body3d.gpu

import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Texture
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * What skin mirrors: a photographer's studio of a few soft boxes in the dark, worked out for every roughness instead of being filtered from a picture.
 * World axes, seen from a viewer at +z.
 */
internal object StudioReflections {
    private const val SIZE = 64
    private const val LEVELS = 6

    /** Direction, how tight it is (larger is smaller), and the light in red, green and blue. */
    private class Box(x: Float, y: Float, z: Float, val tight: Float, val r: Float, val g: Float, val b: Float) {
        private val l = sqrt(x * x + y * y + z * z)
        val x = x / l
        val y = y / l
        val z = z / l
    }

    private val BOXES = listOf(
        // the large box of the key light, high on the left
        Box(-0.62f, 0.62f, 0.42f, 14f, 11f, 10.4f, 9.6f),
        // a tall strip behind the right shoulder and a weaker one behind the left
        Box(0.93f, 0.18f, -0.28f, 20f, 8.0f, 8.4f, 9.2f),
        Box(-0.90f, 0.05f, -0.42f, 18f, 4.0f, 4.2f, 4.5f),
        // the ceiling
        Box(0.10f, 1.0f, 0.05f, 6f, 1.5f, 1.5f, 1.5f),
        // a dim wall behind the viewer
        Box(0.35f, 0.05f, 0.95f, 3f, 0.35f, 0.37f, 0.40f)
    )

    fun build(engine: Engine): Texture {
        val t = Texture.Builder().width(SIZE).height(SIZE).levels(LEVELS).sampler(Texture.Sampler.SAMPLER_CUBEMAP)
            .format(Texture.InternalFormat.RGBA16F).usage(Texture.Usage.DEFAULT).build(engine)
        for (level in 0 until LEVELS) {
            val n = SIZE shr level
            val lod = level / (LEVELS - 1f)
            // the engine reads level = r * (2 - r)
            val rough = 1f - sqrt(max(0f, 1f - lod))
            val px = ByteArray(n * n * 6 * 8)
            var at = 0
            for (face in 0 until 6) for (v in 0 until n) for (u in 0 until n) {
                val s = 2f * (u + 0.5f) / n - 1f
                val w = 1f - 2f * (v + 0.5f) / n
                val x: Float
                val y: Float
                val z: Float
                when (face) {
                    0 -> { x = 1f; y = w; z = -s }
                    1 -> { x = -1f; y = w; z = s }
                    2 -> { x = s; y = 1f; z = -w }
                    3 -> { x = s; y = -1f; z = w }
                    4 -> { x = s; y = w; z = 1f }
                    else -> { x = -s; y = w; z = -1f }
                }
                val c = light(x, y, z, rough)
                for (k in 0 until 3) at = half(px, at, c[k])
                at = half(px, at, 1f)
            }
            t.setImage(engine, level, 0, 0, 0, n, n, 6, Texture.PixelBufferDescriptor(px, px.size, Texture.Format.RGBA, Texture.Type.HALF))
        }
        return t
    }

    private fun light(dx: Float, dy: Float, dz: Float, rough: Float): FloatArray {
        val l = sqrt(dx * dx + dy * dy + dz * dz)
        val x = dx / l
        val y = dy / l
        val z = dz / l
        val base = 0.10f + 0.10f * max(y, 0f) + 0.05f * min(y + 1f, 1f)
        val out = floatArrayOf(base, base, base * 1.04f)
        val spread = 0.5f * rough * rough * (1f + rough * rough)
        for (b in BOXES) {
            val tight = 1f / (1f / b.tight + spread)
            val much = exp(tight * (x * b.x + y * b.y + z * b.z - 1f)) * tight / b.tight
            out[0] += much * b.r
            out[1] += much * b.g
            out[2] += much * b.b
        }
        return out
    }

    /** Writes [v], which is neither negative nor very small nor large, as a 16 bit float. */
    private fun half(to: ByteArray, at: Int, v: Float): Int {
        val bits = v.coerceIn(0.0001f, 60000f).toRawBits()
        val h = ((((bits ushr 23) and 0xff) - 112) shl 10) or ((bits ushr 13) and 0x3ff)
        to[at] = h.toByte()
        to[at + 1] = (h ushr 8).toByte()
        return at + 2
    }
}

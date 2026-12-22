package com.ashrdev.aznd.ui.body3d

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.sqrt

/**
 * The lighting model shared by the per-vertex path of [BodyRenderer] and the normal-map shader.
 * Light directions are in view space: x right, y up, z towards the viewer.
 */
internal object BodyLighting {
    const val AMBIENT = 0.30f
    const val KEY = 0.74f
    const val FILL = 0.20f
    const val RIM = 0.30f
    const val BACK_LIT = 0.45f

    val keyDir: FloatArray = unit(-0.5f, 0.6f, 0.65f)
    val fillDir: FloatArray = unit(0.7f, -0.1f, 0.4f)

    private fun unit(x: Float, y: Float, z: Float): FloatArray {
        val l = sqrt(x * x + y * y + z * z)
        return floatArrayOf(x / l, y / l, z / l)
    }

    fun light(nx: Float, ny: Float, nz: Float): Float {
        val key = maxOf(0f, nx * keyDir[0] + ny * keyDir[1] + nz * keyDir[2])
        val fill = maxOf(0f, nx * fillDir[0] + ny * fillDir[1] + nz * fillDir[2])
        val r = 1f - maxOf(nz, 0f)
        return AMBIENT + KEY * key + FILL * fill + r * r * r * RIM
    }

    /** SkSL / AGSL: samples the object-space normal map and lights it like [light]. Uniforms: rot, keyDir, fillDir. */
    val shaderSource: String = """
        uniform shader nrm;
        uniform float3x3 rot;
        uniform float3 keyDir;
        uniform float3 fillDir;
        half4 main(float2 p) {
            float3 n = rot * (nrm.eval(p).rgb * 2.0 - 1.0);
            n = n / max(length(n), 0.0001);
            float key = max(0.0, dot(n, keyDir));
            float fill = max(0.0, dot(n, fillDir));
            float r = 1.0 - max(n.z, 0.0);
            float l = $AMBIENT + $KEY * key + $FILL * fill + r * r * r * $RIM;
            return half4(half3(l), 1.0);
        }
    """.trimIndent()
}

/**
 * A rest-pose, object-space normal map plus the per-frame uniforms of the shader that lights it.
 * [rotation] is row-major, object space to view space. Used on the UI thread only.
 */
class NormalMapShading(private val levels: List<ImageBitmap>) {
    val rotation = FloatArray(9)
    private var level = 0
    private val platformCache = arrayOfNulls<Any>(levels.size)

    /** The map level in use: the smallest one that still gives about [TEXELS_PER_PIXEL] texels per pixel. */
    val map: ImageBitmap get() = levels[level]

    internal var platform: Any?
        get() = platformCache[level]
        set(value) { platformCache[level] = value }

    /** Picks the map level for a body drawn [bodyHeightPx] pixels tall. Sampling a far larger map than that aliases into speckle. */
    internal fun selectLevel(bodyHeightPx: Float) {
        val wanted = bodyHeightPx * TEXELS_PER_PIXEL
        val current = levels[level].height
        if (current >= wanted * 0.85f && current <= wanted * 2.4f) return
        var pick = 0
        for (i in levels.indices) if (levels[i].height >= wanted) pick = i
        level = pick
    }

    private companion object {
        const val TEXELS_PER_PIXEL = 2.5f
    }
}

/** Builds smaller copies of an object-space normal map by averaging and renormalising 2x2 texel blocks, down to [minSize]. */
internal fun normalMapLevels(top: ImageBitmap, minSize: Int = 256): List<ImageBitmap> {
    val levels = ArrayList<ImageBitmap>()
    levels += top
    var w = top.width
    var h = top.height
    var px = IntArray(w * h)
    top.readPixels(px)
    while (w / 2 >= minSize && h / 2 >= minSize) {
        val nw = w / 2
        val nh = h / 2
        val out = IntArray(nw * nh)
        for (y in 0 until nh) for (x in 0 until nw) {
            var sx = 0f
            var sy = 0f
            var sz = 0f
            for (dy in 0..1) for (dx in 0..1) {
                val c = px[(y * 2 + dy) * w + x * 2 + dx]
                sx += ((c shr 16) and 0xFF) / 127.5f - 1f
                sy += ((c shr 8) and 0xFF) / 127.5f - 1f
                sz += (c and 0xFF) / 127.5f - 1f
            }
            val l = kotlin.math.sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
            val r = ((sx / l + 1f) * 127.5f).toInt().coerceIn(0, 255)
            val g = ((sy / l + 1f) * 127.5f).toInt().coerceIn(0, 255)
            val b = ((sz / l + 1f) * 127.5f).toInt().coerceIn(0, 255)
            out[y * nw + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        levels += imageBitmapFromArgb(out, nw, nh)
        px = out
        w = nw
        h = nh
    }
    return levels
}

/** An opaque ImageBitmap from ARGB pixels, row by row. */
internal expect fun imageBitmapFromArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap

/** Whether this device can draw with a [NormalMapShading] (Android needs API 33 for runtime shaders). */
expect fun normalMapShadingSupported(): Boolean

/**
 * Like [drawTriangleList] but with texture coordinates (pixels of the map, two floats a vertex) and a normal-map
 * shader; [colors] are the unlit part colours, which are multiplied with the lighting.
 */
expect fun androidx.compose.ui.graphics.drawscope.DrawScope.drawShadedTriangleList(
    positions: FloatArray,
    colors: IntArray,
    texCoords: FloatArray,
    vertexCount: Int,
    shading: NormalMapShading
)

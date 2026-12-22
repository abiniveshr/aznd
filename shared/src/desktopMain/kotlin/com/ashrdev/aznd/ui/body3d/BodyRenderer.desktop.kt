package com.ashrdev.aznd.ui.body3d

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.Shader
import org.jetbrains.skia.VertexMode

private val trianglePaint = Paint().apply {
    isAntiAlias = false
    color = 0xFFFFFFFF.toInt()
}

private val linePaint = Paint().apply {
    isAntiAlias = true
    mode = PaintMode.STROKE
}

/** Skia wants exactly sized arrays; these are kept between frames and padded with degenerate triangles. */
private var triPositions = FloatArray(0)
private var triColors = IntArray(0)
private var linePoints = FloatArray(0)

private const val PAD_TRIANGLES = 2048

actual fun DrawScope.drawTriangleList(positions: FloatArray, colors: IntArray, vertexCount: Int) {
    val padded = (vertexCount + PAD_TRIANGLES * 3 - 1) / (PAD_TRIANGLES * 3) * (PAD_TRIANGLES * 3)
    if (triPositions.size != padded * 2) {
        triPositions = FloatArray(padded * 2)
        triColors = IntArray(padded)
    }
    positions.copyInto(triPositions, 0, 0, vertexCount * 2)
    triPositions.fill(0f, vertexCount * 2, triPositions.size)
    colors.copyInto(triColors, 0, 0, vertexCount)
    triColors.fill(0, vertexCount, triColors.size)
    drawContext.canvas.nativeCanvas.drawVertices(
        VertexMode.TRIANGLES, triPositions, triColors, null, null, BlendMode.MODULATE, trianglePaint
    )
}

actual fun DrawScope.drawLineList(points: FloatArray, floatCount: Int, argb: Int, strokeWidth: Float) {
    val padded = (floatCount + 8191) / 8192 * 8192
    if (linePoints.size != padded) linePoints = FloatArray(padded)
    points.copyInto(linePoints, 0, 0, floatCount)
    linePoints.fill(0f, floatCount, linePoints.size)
    linePaint.color = argb
    linePaint.strokeWidth = strokeWidth
    drawContext.canvas.nativeCanvas.drawLines(linePoints, linePaint)
}

actual fun normalMapShadingSupported(): Boolean = true

private val shadedPaint = Paint().apply {
    isAntiAlias = false
    color = 0xFFFFFFFF.toInt()
}

private val normalEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(BodyLighting.shaderSource) }
private var shadedTexCoords = FloatArray(0)

private class MapShader(val image: Image, val shader: Shader)

/** The uniforms in declaration order: rot (column-major), keyDir, fillDir. */
private fun uniformBytes(shading: NormalMapShading): ByteArray {
    val v = FloatArray(15)
    val r = shading.rotation
    for (c in 0 until 3) for (row in 0 until 3) v[c * 3 + row] = r[row * 3 + c]
    BodyLighting.keyDir.copyInto(v, 9)
    BodyLighting.fillDir.copyInto(v, 12)
    val bytes = ByteArray(v.size * 4)
    for (i in v.indices) {
        val bits = v[i].toRawBits()
        for (k in 0 until 4) bytes[i * 4 + k] = (bits shr (8 * k)).toByte()
    }
    return bytes
}

actual fun DrawScope.drawShadedTriangleList(
    positions: FloatArray,
    colors: IntArray,
    texCoords: FloatArray,
    vertexCount: Int,
    shading: NormalMapShading
) {
    val map = shading.platform as? MapShader ?: run {
        val image = Image.makeFromBitmap(shading.map.asSkiaBitmap())
        MapShader(image, image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)))
            .also { shading.platform = it }
    }
    val padded = (vertexCount + PAD_TRIANGLES * 3 - 1) / (PAD_TRIANGLES * 3) * (PAD_TRIANGLES * 3)
    if (triPositions.size != padded * 2) {
        triPositions = FloatArray(padded * 2)
        triColors = IntArray(padded)
    }
    if (shadedTexCoords.size != padded * 2) shadedTexCoords = FloatArray(padded * 2)
    positions.copyInto(triPositions, 0, 0, vertexCount * 2)
    triPositions.fill(0f, vertexCount * 2, triPositions.size)
    colors.copyInto(triColors, 0, 0, vertexCount)
    triColors.fill(0, vertexCount, triColors.size)
    texCoords.copyInto(shadedTexCoords, 0, 0, vertexCount * 2)
    shadedTexCoords.fill(0f, vertexCount * 2, shadedTexCoords.size)
    shadedPaint.shader = normalEffect.makeShader(Data.makeFromBytes(uniformBytes(shading)), arrayOf(map.shader), null)
    drawContext.canvas.nativeCanvas.drawVertices(
        VertexMode.TRIANGLES, triPositions, triColors, shadedTexCoords, null, BlendMode.MODULATE, shadedPaint
    )
}

internal actual fun imageBitmapFromArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteArray(pixels.size * 4)
    for (i in pixels.indices) {
        val c = pixels[i]
        bytes[i * 4] = c.toByte()
        bytes[i * 4 + 1] = (c shr 8).toByte()
        bytes[i * 4 + 2] = (c shr 16).toByte()
        bytes[i * 4 + 3] = (c ushr 24).toByte()
    }
    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    return Image.makeRaster(info, bytes, width * 4).toComposeImageBitmap()
}

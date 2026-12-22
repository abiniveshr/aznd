package com.ashrdev.aznd.ui.body3d

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas

private val trianglePaint = Paint().apply {
    isAntiAlias = false
    isDither = false
    color = 0xFFFFFFFF.toInt()
}

private val linePaint = Paint().apply {
    isAntiAlias = true
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.BUTT
}

actual fun DrawScope.drawTriangleList(positions: FloatArray, colors: IntArray, vertexCount: Int) {
    drawContext.canvas.nativeCanvas.drawVertices(
        android.graphics.Canvas.VertexMode.TRIANGLES, vertexCount * 2, positions, 0,
        null, 0, colors, 0, null, 0, 0, trianglePaint
    )
}

actual fun DrawScope.drawLineList(points: FloatArray, floatCount: Int, argb: Int, strokeWidth: Float) {
    linePaint.color = argb
    linePaint.strokeWidth = strokeWidth
    drawContext.canvas.nativeCanvas.drawLines(points, 0, floatCount, linePaint)
}

private val shadedPaint = Paint().apply {
    isAntiAlias = false
    isDither = false
    color = 0xFFFFFFFF.toInt()
}

actual fun normalMapShadingSupported(): Boolean = Build.VERSION.SDK_INT >= 33

actual fun DrawScope.drawShadedTriangleList(
    positions: FloatArray,
    colors: IntArray,
    texCoords: FloatArray,
    vertexCount: Int,
    shading: NormalMapShading
) {
    if (Build.VERSION.SDK_INT < 33) {
        drawTriangleList(positions, colors, vertexCount)
        return
    }
    drawShaded(positions, colors, texCoords, vertexCount, shading)
}

@RequiresApi(33)
private fun DrawScope.drawShaded(
    positions: FloatArray,
    colors: IntArray,
    texCoords: FloatArray,
    vertexCount: Int,
    shading: NormalMapShading
) {
    val shader = shading.platform as? RuntimeShader ?: RuntimeShader(BodyLighting.shaderSource).also {
        val map = BitmapShader(shading.map.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        map.filterMode = BitmapShader.FILTER_MODE_LINEAR
        it.setInputShader("nrm", map)
        it.setFloatUniform("keyDir", BodyLighting.keyDir)
        it.setFloatUniform("fillDir", BodyLighting.fillDir)
        shading.platform = it
    }
    val r = shading.rotation
    shader.setFloatUniform(
        "rot",
        floatArrayOf(r[0], r[3], r[6], r[1], r[4], r[7], r[2], r[5], r[8])
    )
    shadedPaint.shader = shader
    drawContext.canvas.nativeCanvas.drawVertices(
        android.graphics.Canvas.VertexMode.TRIANGLES, vertexCount * 2, positions, 0,
        texCoords, 0, colors, 0, null, 0, 0, shadedPaint
    )
}

internal actual fun imageBitmapFromArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    android.graphics.Bitmap.createBitmap(pixels, width, height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()

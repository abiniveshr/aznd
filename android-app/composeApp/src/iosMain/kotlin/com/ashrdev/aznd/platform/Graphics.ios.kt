package com.ashrdev.aznd.platform

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.skiaPaint
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.skiaShader
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Matrix33

// Skia (skiko) renders on iOS as on desktop, so these are the desktop actuals; decodeImage also reads HEIC through UIImage (ImageDecode.ios.kt).

actual fun encodePng(image: ImageBitmap): ByteArray? = try {
    Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes
} catch (_: Exception) {
    null
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? = try {
    decodeEncodedImage(bytes)?.toComposeImageBitmap()
} catch (_: Exception) {
    null
}

actual fun imageBitmapFromArgb(px: IntArray, w: Int, h: Int): ImageBitmap {
    // An int is stored little-endian: B, G, R, A in memory, which is Skia's BGRA_8888, not premultiplied.
    val bytes = ByteArray(w * h * 4)
    for (i in 0 until w * h) {
        val c = px[i]
        bytes[i * 4] = c.toByte()
        bytes[i * 4 + 1] = (c shr 8).toByte()
        bytes[i * 4 + 2] = (c shr 16).toByte()
        bytes[i * 4 + 3] = (c ushr 24).toByte()
    }
    return fromBytes(w, h, bytes, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
}

actual fun ImageBitmap.rawPixelBytes(): ByteArray {
    val bitmap = asSkiaBitmap()
    return bitmap.readPixels(ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL), width * 4, 0, 0)
        ?: ByteArray(width * height * 4)
}

actual fun imageBitmapFromRawPixels(w: Int, h: Int, bytes: ByteArray): ImageBitmap =
    fromBytes(w, h, bytes, ColorType.RGBA_8888, ColorAlphaType.PREMUL)

private fun fromBytes(w: Int, h: Int, bytes: ByteArray, type: ColorType, alpha: ColorAlphaType): ImageBitmap {
    val bitmap = Bitmap()
    bitmap.installPixels(ImageInfo(w, h, type, alpha), bytes, w * 4)
    return Image.makeFromBitmap(bitmap).toComposeImageBitmap()
}

actual fun ImageBitmap.release() {}

actual fun Shader.withLocalMatrix(matrix: Matrix): Shader {
    val v = matrix.values
    return skiaShader.makeWithLocalMatrix(Matrix33(v[0], v[4], v[12], v[1], v[5], v[13], v[3], v[7], v[15])).asComposeShader()
}

actual fun Canvas.drawImageInRect(image: ImageBitmap, left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
    save()
    translate(left, top)
    scale((right - left) / image.width, (bottom - top) / image.height)
    drawImage(image, Offset.Zero, paint)
    restore()
}

actual fun Paint.setDither(on: Boolean) {
    skiaPaint.isDither = on
}

actual fun encodeJpeg(image: ImageBitmap, quality: Int): ByteArray? = try {
    Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, quality)?.bytes
} catch (_: Exception) {
    null
}

actual fun Canvas.drawImageRegion(
    image: ImageBitmap, srcLeft: Int, srcTop: Int, srcRight: Int, srcBottom: Int,
    dstLeft: Float, dstTop: Float, dstRight: Float, dstBottom: Float, paint: Paint
) {
    val sw = (srcRight - srcLeft).coerceAtLeast(1)
    val sh = (srcBottom - srcTop).coerceAtLeast(1)
    save()
    clipRect(dstLeft, dstTop, dstRight, dstBottom)
    translate(dstLeft, dstTop)
    scale((dstRight - dstLeft) / sw, (dstBottom - dstTop) / sh)
    translate(-srcLeft.toFloat(), -srcTop.toFloat())
    clipRect(srcLeft.toFloat(), srcTop.toFloat(), srcRight.toFloat(), srcBottom.toFloat())
    drawImage(image, Offset.Zero, paint)
    restore()
}

actual fun ImageBitmap.scaledTo(w: Int, h: Int, filter: Boolean): ImageBitmap {
    if (w == width && h == height) return this
    val out = androidx.compose.ui.graphics.ImageBitmap(w, h)
    val canvas = Canvas(out)
    val paint = Paint()
    paint.isAntiAlias = false
    paint.filterQuality = if (filter) androidx.compose.ui.graphics.FilterQuality.Low else androidx.compose.ui.graphics.FilterQuality.None
    canvas.scale(w / width.toFloat(), h / height.toFloat())
    canvas.drawImage(this, Offset.Zero, paint)
    return out
}

actual fun Canvas.saveCount(): Int = nativeCanvas.saveCount

actual fun Canvas.restoreToCount(count: Int) {
    nativeCanvas.restoreToCount(count)
}

actual fun ImageBitmap.argbPixels(): IntArray {
    val px = IntArray(width * height)
    readPixels(px, 0, 0, width, height, 0, width)
    return px
}

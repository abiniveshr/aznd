package com.ashrdev.aznd.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.nativePaint
import androidx.compose.ui.graphics.setFrom
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

actual fun encodePng(image: ImageBitmap): ByteArray? = try {
    val out = ByteArrayOutputStream()
    if (image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else null
} catch (_: Exception) {
    null
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

actual fun imageBitmapFromArgb(px: IntArray, w: Int, h: Int): ImageBitmap =
    Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()

actual fun ImageBitmap.rawPixelBytes(): ByteArray {
    val bitmap = asAndroidBitmap()
    val buffer = ByteBuffer.allocate(bitmap.byteCount)
    bitmap.copyPixelsToBuffer(buffer)
    return buffer.array()
}

actual fun imageBitmapFromRawPixels(w: Int, h: Int, bytes: ByteArray): ImageBitmap {
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
    return bitmap.asImageBitmap()
}

actual fun ImageBitmap.release() {
    asAndroidBitmap().recycle()
}

actual fun Shader.withLocalMatrix(matrix: Matrix): Shader {
    val m = android.graphics.Matrix()
    m.setFrom(matrix)
    setLocalMatrix(m)
    return this
}

actual fun Canvas.drawImageInRect(image: ImageBitmap, left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
    nativeCanvas.drawBitmap(image.asAndroidBitmap(), null, RectF(left, top, right, bottom), paint.nativePaint)
}

actual fun Paint.setDither(on: Boolean) {
    nativePaint.isDither = on
}

actual fun encodeJpeg(image: ImageBitmap, quality: Int): ByteArray? = try {
    val out = ByteArrayOutputStream()
    if (image.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, quality, out)) out.toByteArray() else null
} catch (_: Exception) {
    null
}

actual fun Canvas.drawImageRegion(
    image: ImageBitmap, srcLeft: Int, srcTop: Int, srcRight: Int, srcBottom: Int,
    dstLeft: Float, dstTop: Float, dstRight: Float, dstBottom: Float, paint: Paint
) {
    nativeCanvas.drawBitmap(
        image.asAndroidBitmap(), android.graphics.Rect(srcLeft, srcTop, srcRight, srcBottom),
        RectF(dstLeft, dstTop, dstRight, dstBottom), paint.nativePaint
    )
}

actual fun ImageBitmap.scaledTo(w: Int, h: Int, filter: Boolean): ImageBitmap =
    Bitmap.createScaledBitmap(asAndroidBitmap(), w, h, filter).asImageBitmap()

actual fun Canvas.saveCount(): Int = nativeCanvas.saveCount

actual fun Canvas.restoreToCount(count: Int) {
    nativeCanvas.restoreToCount(count)
}

actual fun ImageBitmap.argbPixels(): IntArray {
    val bitmap = asAndroidBitmap()
    val px = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return px
}

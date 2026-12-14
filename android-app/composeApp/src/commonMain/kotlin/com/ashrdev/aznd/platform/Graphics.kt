package com.ashrdev.aznd.platform

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader

// The few bitmap and shader operations common Compose graphics cannot do: PNG in and out, pixels from and to raw
// memory, and a shader's local matrix. Android implements them on android.graphics, desktop (and later iOS) on Skia.

/** [image] as PNG bytes, or null if it cannot be encoded. */
expect fun encodePng(image: ImageBitmap): ByteArray?

/** The picture in [bytes] (PNG, JPEG, WebP ...), or null if it cannot be decoded. */
expect fun decodeImage(bytes: ByteArray): ImageBitmap?

/** A [w] x [h] bitmap from non-premultiplied ARGB ints, like android Bitmap.createBitmap(colors, w, h, ARGB_8888). */
expect fun imageBitmapFromArgb(px: IntArray, w: Int, h: Int): ImageBitmap

/** The bitmap's premultiplied pixels as raw bytes, R G B A per pixel, row after row (android Bitmap.copyPixelsToBuffer on ARGB_8888). */
expect fun ImageBitmap.rawPixelBytes(): ByteArray

/** The bitmap made from bytes of [rawPixelBytes] (android Bitmap.copyPixelsFromBuffer). */
expect fun imageBitmapFromRawPixels(w: Int, h: Int, bytes: ByteArray): ImageBitmap

/** Hints that the bitmap is not needed any more, so its memory can go at once (android Bitmap.recycle; nothing where the GC does it). */
expect fun ImageBitmap.release()

/**
 * Sets the shader's local matrix and returns the shader to use from now on. Android changes this shader and returns it
 * (so a brush that holds it sees the move at once); Skia shaders cannot be changed, so a new one comes back.
 */
expect fun Shader.withLocalMatrix(matrix: Matrix): Shader

/** Draws all of [image] scaled into the (float) rectangle, like android Canvas.drawBitmap(bitmap, null, RectF, paint). */
expect fun Canvas.drawImageInRect(image: ImageBitmap, left: Float, top: Float, right: Float, bottom: Float, paint: Paint)

/** Turns dithering of the paint on or off (Compose paints dither on Android; android.graphics.Paint(ANTI_ALIAS_FLAG) does not). */
expect fun Paint.setDither(on: Boolean)

/** A paint as android.graphics.Paint(Paint.ANTI_ALIAS_FLAG) is: anti-aliased (unless [antiAlias] is false), no dither, no bitmap filtering. */
fun plainPaint(antiAlias: Boolean = true): Paint {
    val p = Paint()
    p.isAntiAlias = antiAlias
    p.filterQuality = androidx.compose.ui.graphics.FilterQuality.None
    p.setDither(false)
    return p
}

/** [image] as JPEG bytes at [quality] (0..100), or null if it cannot be encoded (android Bitmap.compress JPEG). */
expect fun encodeJpeg(image: ImageBitmap, quality: Int): ByteArray?

/**
 * Draws the pixels [srcLeft],[srcTop] to [srcRight],[srcBottom] of [image] scaled into the (float) rectangle, like android
 * Canvas.drawBitmap(bitmap, Rect, RectF, paint).
 */
expect fun Canvas.drawImageRegion(
    image: ImageBitmap, srcLeft: Int, srcTop: Int, srcRight: Int, srcBottom: Int,
    dstLeft: Float, dstTop: Float, dstRight: Float, dstBottom: Float, paint: Paint
)

/** Draws [image] with its corner moved by [matrix], like android Canvas.drawBitmap(bitmap, matrix, paint). */
fun Canvas.drawImageWithMatrix(image: ImageBitmap, matrix: Matrix, paint: Paint) {
    save()
    concat(matrix)
    drawImage(image, androidx.compose.ui.geometry.Offset.Zero, paint)
    restore()
}

/** [image] scaled to [w] by [h] (android Bitmap.createScaledBitmap; [filter] smooths the scaling). */
expect fun ImageBitmap.scaledTo(w: Int, h: Int, filter: Boolean): ImageBitmap

/** The canvas's save count (android Canvas.getSaveCount): [restoreToCount] with a count taken before a save undoes that save and what came after. */
expect fun Canvas.saveCount(): Int

/** Restores the canvas to the state it had when [saveCount] was [count]. */
expect fun Canvas.restoreToCount(count: Int)

/** Saves the canvas and returns what [restoreToCount] needs to get back to this state (android Canvas.save()). */
fun Canvas.saveForRestore(): Int {
    val n = saveCount()
    save()
    return n
}

/** Pixels of the bitmap as non-premultiplied ARGB ints, row after row (android Bitmap.getPixels over the whole bitmap). */
expect fun ImageBitmap.argbPixels(): IntArray

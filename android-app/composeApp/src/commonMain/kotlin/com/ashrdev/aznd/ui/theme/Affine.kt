package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.graphics.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * A 2D affine transform in the form of android.graphics.Matrix (x' = a x + c y + tx, y' = b x + d y + ty), with the same
 * "post" operations, so a shader's local matrix is worked out exactly as it was on android.graphics.
 */
internal class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {

    /** This, then a translation. */
    fun postTranslate(dx: Float, dy: Float) = Affine(a, b, c, d, tx + dx, ty + dy)

    /** This, then a turn of [degrees] about the origin. */
    fun postRotate(degrees: Float): Affine = postRotate(degrees, 0f, 0f)

    /** This, then a turn of [degrees] about ([px], [py]). */
    fun postRotate(degrees: Float, px: Float, py: Float): Affine {
        val rad = degrees * (PI / 180.0)
        val s = snap(sin(rad)).toFloat()
        val co = snap(cos(rad)).toFloat()
        val rtx = px - co * px + s * py
        val rty = py - s * px - co * py
        return Affine(
            co * a - s * b, s * a + co * b,
            co * c - s * d, s * c + co * d,
            co * tx - s * ty + rtx, s * tx + co * ty + rty
        )
    }

    /** This, then a scale about the origin. */
    fun postScale(sx: Float, sy: Float) = Affine(a * sx, b * sy, c * sx, d * sy, tx * sx, ty * sy)

    /** This, then a scale about ([px], [py]). */
    fun postScale(sx: Float, sy: Float, px: Float, py: Float): Affine =
        Affine(a * sx, b * sy, c * sx, d * sy, tx * sx + px - px * sx, ty * sy + py - py * sy)

    fun toMatrix(): Matrix = Matrix(
        floatArrayOf(
            a, b, 0f, 0f,
            c, d, 0f, 0f,
            0f, 0f, 1f, 0f,
            tx, ty, 0f, 1f
        )
    )

    companion object {
        val Identity = Affine(1f, 0f, 0f, 1f, 0f, 0f)
        fun scale(sx: Float, sy: Float) = Affine(sx, 0f, 0f, sy, 0f, 0f)
        fun translate(dx: Float, dy: Float) = Affine(1f, 0f, 0f, 1f, dx, dy)

        // Skia snaps a sine or cosine that is nearly zero (a quarter turn) to zero.
        private fun snap(v: Double): Double = if (abs(v) <= 1.0 / 4096.0) 0.0 else v
    }
}

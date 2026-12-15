package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.toArgb
import com.ashrdev.aznd.platform.plainPaint
import com.ashrdev.aznd.platform.setDither
import kotlin.math.roundToInt

// Small helpers that let the painter keep its android.graphics habits (ARGB int colours, 0..255 alphas, the old paint flags) on
// common Compose graphics.

/** The paint's colour as an ARGB int (android Paint.color). */
internal var Paint.argb: Int
    get() = color.toArgb()
    set(v) { color = Color(v) }

/** The paint's alpha as 0..255 (android Paint.alpha); setting it keeps the colour's red, green and blue. */
internal var Paint.alpha255: Int
    get() = (alpha * 255f).roundToInt()
    set(v) { alpha = v / 255f }

/** android Paint(Paint.ANTI_ALIAS_FLAG). */
internal fun flexPaint(): Paint = plainPaint()

/** android Paint(Paint.ANTI_ALIAS_FLAG) stroking. */
internal fun flexStrokePaint(): Paint = plainPaint().also { it.style = PaintingStyle.Stroke }

/** android Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG). */
internal fun flexBitmapPaint(): Paint = plainPaint().also { it.filterQuality = FilterQuality.Low }

/** android Paint(Paint.FILTER_BITMAP_FLAG): no anti-aliasing, smooth bitmap scaling. */
internal fun flexFilterPaint(): Paint = plainPaint(antiAlias = false).also { it.filterQuality = FilterQuality.Low }

/** android Paint(): no flags at all. */
internal fun flexBarePaint(): Paint = plainPaint(antiAlias = false)

/** android Paint.xfermode = PorterDuffXfermode(CLEAR). */
internal val CLEAR_BLEND = BlendMode.Clear

/** java.lang.Math.toRadians, exactly. */
internal fun toRadians(degrees: Double): Double = degrees * 0.017453292519943295

/** java.lang.Math.toDegrees, exactly. */
internal fun toDegrees(radians: Double): Double = radians * 57.29577951308232

// Canvas calls the painter makes in android.graphics form.

/** android Canvas.drawRoundRect(RectF, rx, ry, paint). */
internal fun androidx.compose.ui.graphics.Canvas.drawRoundRect(r: androidx.compose.ui.geometry.Rect, rx: Float, ry: Float, paint: Paint) =
    drawRoundRect(r.left, r.top, r.right, r.bottom, rx, ry, paint)

/** android Canvas.drawCircle(cx, cy, radius, paint). */
internal fun androidx.compose.ui.graphics.Canvas.drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) =
    drawCircle(androidx.compose.ui.geometry.Offset(cx, cy), radius, paint)

/** android Canvas.drawLine(x0, y0, x1, y1, paint). */
internal fun androidx.compose.ui.graphics.Canvas.drawLine(x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint) =
    drawLine(androidx.compose.ui.geometry.Offset(x0, y0), androidx.compose.ui.geometry.Offset(x1, y1), paint)

/** android Canvas.rotate(degrees, px, py): the canvas turned about a point, through the same matrix Skia builds for it. */
internal fun androidx.compose.ui.graphics.Canvas.rotateAbout(degrees: Float, px: Float, py: Float) =
    concat(com.ashrdev.aznd.ui.theme.Affine.Identity.postRotate(degrees, px, py).toMatrix())

/** android Canvas.scale(sx, sy, px, py). */
internal fun androidx.compose.ui.graphics.Canvas.scaleAbout(sx: Float, sy: Float, px: Float, py: Float) =
    concat(com.ashrdev.aznd.ui.theme.Affine(sx, 0f, 0f, sy, px - px * sx, py - py * sy).toMatrix())

/** android Paint.reset() followed by setting the anti-alias flag: a plain anti-aliased fill paint again. */
internal fun Paint.resetPlain() {
    color = Color.Black
    style = PaintingStyle.Fill
    strokeWidth = 0f
    strokeCap = androidx.compose.ui.graphics.StrokeCap.Butt
    strokeJoin = androidx.compose.ui.graphics.StrokeJoin.Miter
    strokeMiterLimit = 4f
    shader = null
    blendMode = BlendMode.SrcOver
    colorFilter = null
    pathEffect = null
    filterQuality = FilterQuality.None
    setDither(false)
    isAntiAlias = true
}

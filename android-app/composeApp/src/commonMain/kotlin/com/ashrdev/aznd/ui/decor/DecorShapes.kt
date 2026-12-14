package com.ashrdev.aznd.ui.decor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import com.ashrdev.aznd.platform.plainPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Scratch objects for drawing; one per thread so the painter (any thread) and Compose can both draw. */
class DecorKit {
    val paint = plainPaint()
    val path = Path()
    val path2 = Path()
    val rect = KRect()
}

/** A rectangle that is set again and again while drawing (android RectF). */
class KRect {
    var left = 0f
    var top = 0f
    var right = 0f
    var bottom = 0f

    fun set(l: Float, t: Float, r: Float, b: Float) {
        left = l; top = t; right = r; bottom = b
    }
}

private fun Canvas.drawRect(r: KRect, p: Paint) = drawRect(r.left, r.top, r.right, r.bottom, p)
private fun Canvas.drawOval(r: KRect, p: Paint) = drawOval(r.left, r.top, r.right, r.bottom, p)
private fun Canvas.drawRoundRect(r: KRect, rx: Float, ry: Float, p: Paint) = drawRoundRect(r.left, r.top, r.right, r.bottom, rx, ry, p)
private fun Canvas.clipRect(r: KRect) = clipRect(r.left, r.top, r.right, r.bottom)
private fun Canvas.drawLine(x1: Float, y1: Float, x2: Float, y2: Float, p: Paint) = drawLine(Offset(x1, y1), Offset(x2, y2), p)
private fun Canvas.drawCircle(cx: Float, cy: Float, r: Float, p: Paint) = drawCircle(Offset(cx, cy), r, p)

/**
 * A vector shape of the built-in catalog. [aspect] is width / height (0: it stretches to its box, like a string of lights).
 * [slots] names the colours the art uses; [defaults] are used where a decoration sets none (a role, or a fixed festive colour).
 * [draw] paints inside (l, t, r, b) with [colors] (ARGB, one per slot).
 */
class DecorShape(
    val id: String,
    val label: String,
    val group: String,
    val aspect: Float,
    val slots: List<String>,
    val defaults: List<ColorRef>,
    val draw: (DecorKit, Canvas, Float, Float, Float, Float, IntArray) -> Unit
)

private fun fx(c: Int, a: Float): Int = (c and 0xFFFFFF) or (((c ushr 24) * a).toInt().coerceIn(0, 255) shl 24)
private fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(s: Int) = (((a ushr s) and 255) * (1 - t) + ((b ushr s) and 255) * t).toInt().coerceIn(0, 255)
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

private fun Paint.fill(c: Int): Paint { style = PaintingStyle.Fill; color = Color(c); shader = null; strokeCap = StrokeCap.Butt; return this }
private fun Paint.line(c: Int, w: Float): Paint { style = PaintingStyle.Stroke; color = Color(c); strokeWidth = w; shader = null; strokeCap = StrokeCap.Round; strokeJoin = StrokeJoin.Round; return this }

private fun star(p: Path, cx: Float, cy: Float, ro: Float, ri: Float, points: Int = 5) {
    p.rewind()
    for (i in 0 until points * 2) {
        val a = -PI / 2 + i * PI / points
        val r = if (i % 2 == 0) ro else ri
        val x = cx + (cos(a) * r).toFloat()
        val y = cy + (sin(a) * r).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
}

private fun ellipse(k: DecorKit, c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, p: Paint) {
    k.rect.set(cx - rx, cy - ry, cx + rx, cy + ry); c.drawOval(k.rect, p)
}

/** The built-in vector art. Colours default to theme roles; the Christmas pieces default to festive fixed colours. */
object DecorShapes {
    private val primary = listOf(ColorRef.of(DecorRole.PRIMARY))
    private val ice = ColorRef.fixed(0xFFEAF4FF.toInt())
    private val iceEdge = ColorRef.fixed(0xFF7FA6CC.toInt())
    private val red = ColorRef.fixed(0xFFC62828.toInt())
    private val green = ColorRef.fixed(0xFF2E7D32.toInt())
    private val gold = ColorRef.fixed(0xFFF2B632.toInt())

    private fun simple(id: String, label: String, aspect: Float, draw: (DecorKit, Canvas, Float, Float, Float, Float, Int) -> Unit) =
        DecorShape(id, label, "Basic", aspect, listOf("Colour"), primary) { k, c, l, t, r, b, col -> draw(k, c, l, t, r, b, col[0]) }

    val all: List<DecorShape> = listOf(
        simple("bar", "Bar", 0f) { k, c, l, t, r, b, col -> k.rect.set(l, t, r, b); c.drawRect(k.rect, k.paint.fill(col)) },
        simple("circle", "Circle", 1f) { k, c, l, t, r, b, col -> ellipse(k, c, (l + r) / 2, (t + b) / 2, (r - l) / 2, (b - t) / 2, k.paint.fill(col)) },
        simple("ring", "Ring", 1f) { k, c, l, t, r, b, col ->
            val w = min(r - l, b - t) * 0.12f
            ellipse(k, c, (l + r) / 2, (t + b) / 2, (r - l) / 2 - w / 2, (b - t) / 2 - w / 2, k.paint.line(col, w))
        },
        simple("rect", "Rounded square", 1f) { k, c, l, t, r, b, col -> k.rect.set(l, t, r, b); val rad = min(r - l, b - t) * 0.22f; c.drawRoundRect(k.rect, rad, rad, k.paint.fill(col)) },
        simple("diamond", "Diamond", 0.8f) { k, c, l, t, r, b, col ->
            k.path.rewind(); k.path.moveTo((l + r) / 2, t); k.path.lineTo(r, (t + b) / 2); k.path.lineTo((l + r) / 2, b); k.path.lineTo(l, (t + b) / 2); k.path.close()
            c.drawPath(k.path, k.paint.fill(col))
        },
        simple("triangle", "Triangle", 1.1f) { k, c, l, t, r, b, col ->
            k.path.rewind(); k.path.moveTo((l + r) / 2, t); k.path.lineTo(r, b); k.path.lineTo(l, b); k.path.close(); c.drawPath(k.path, k.paint.fill(col))
        },
        simple("star", "Star", 1f) { k, c, l, t, r, b, col ->
            val s = min(r - l, b - t) / 2; star(k.path, (l + r) / 2, (t + b) / 2 + s * 0.06f, s, s * 0.42f); c.drawPath(k.path, k.paint.fill(col))
        },
        simple("heart", "Heart", 1.05f) { k, c, l, t, r, b, col ->
            val w = r - l; val h = b - t
            k.path.rewind(); k.path.moveTo(l + w / 2, t + h * 0.95f)
            k.path.cubicTo(l - w * 0.2f, t + h * 0.45f, l + w * 0.1f, t - h * 0.1f, l + w / 2, t + h * 0.28f)
            k.path.cubicTo(r - w * 0.1f, t - h * 0.1f, r + w * 0.2f, t + h * 0.45f, l + w / 2, t + h * 0.95f)
            c.drawPath(k.path, k.paint.fill(col))
        },
        simple("line", "Line", 0f) { k, c, l, t, r, b, col ->
            val h = (b - t); k.paint.line(col, max(1f, h * 0.5f)); c.drawLine(l + h / 4, (t + b) / 2, r - h / 4, (t + b) / 2, k.paint)
        },
        simple("dots", "Row of dots", 0f) { k, c, l, t, r, b, col ->
            val h = b - t; val step = h * 1.6f; val n = max(2, ((r - l) / step).toInt()); val gap = (r - l) / n
            k.paint.fill(col); for (i in 0 until n) c.drawCircle(l + gap * (i + 0.5f), (t + b) / 2, h * 0.32f, k.paint)
        },
        simple("wave", "Wave", 0f) { k, c, l, t, r, b, col ->
            val h = b - t; val seg = h * 2.4f; val n = max(1, ((r - l) / seg).toInt()); val sw = (r - l) / n
            k.path.rewind(); k.path.moveTo(l, (t + b) / 2)
            for (i in 0 until n) {
                val x0 = l + sw * i
                k.path.quadraticTo(x0 + sw * 0.25f, t, x0 + sw * 0.5f, (t + b) / 2); k.path.quadraticTo(x0 + sw * 0.75f, b, x0 + sw, (t + b) / 2)
            }
            c.drawPath(k.path, k.paint.line(col, h * 0.22f))
        },

        DecorShape("snowflake", "Snowflake", "Christmas", 1f, listOf("Flake", "Edge"), listOf(ice, iceEdge)) { k, c, l, t, r, b, col ->
            val cx = (l + r) / 2; val cy = (t + b) / 2; val rad = min(r - l, b - t) / 2 * 0.94f
            for (pass in 0..1) {
                val w = if (pass == 0) rad * 0.17f else rad * 0.085f
                k.paint.line(if (pass == 0) col[1] else col[0], w)
                for (i in 0 until 6) {
                    val a = i * PI / 3 - PI / 2
                    val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
                    c.drawLine(cx, cy, cx + dx * rad, cy + dy * rad, k.paint)
                    for ((at, len) in listOf(0.46f to 0.3f, 0.72f to 0.2f)) {
                        for (s in intArrayOf(-1, 1)) {
                            val ba = a + s * PI / 4
                            val bx = cx + dx * rad * at; val by = cy + dy * rad * at
                            c.drawLine(bx, by, bx + cos(ba).toFloat() * rad * len, by + sin(ba).toFloat() * rad * len, k.paint)
                        }
                    }
                }
            }
        },
        DecorShape("holly", "Holly", "Christmas", 1.3f, listOf("Leaf", "Berry"), listOf(green, red)) { k, c, l, t, r, b, col ->
            val w = r - l; val h = b - t; val s = min(w / 1.3f, h)
            val bx = (l + r) / 2; val by = t + h * 0.74f; val len = s * 0.78f
            for (side in intArrayOf(-1, 1)) {
                c.save(); c.translate(bx, by); c.rotate(side * 62f)
                val p = k.path; p.rewind(); p.moveTo(0f, 0f)
                val pts = floatArrayOf(0.22f, 0.5f, 0.78f)
                for ((i, f) in pts.withIndex()) { // right side: points and dips
                    p.quadraticTo(len * 0.1f, -len * (f - 0.1f), len * (if (i == 2) 0.07f else 0.16f), -len * f)
                    p.lineTo(len * 0.02f, -len * (f + 0.07f))
                }
                p.lineTo(0f, -len)
                for ((i, f) in pts.reversed().withIndex()) {
                    p.lineTo(-len * 0.02f, -len * (f + 0.07f))
                    p.quadraticTo(-len * (if (i == 0) 0.07f else 0.16f), -len * f, -len * 0.1f, -len * (f - 0.1f))
                }
                p.close()
                c.drawPath(p, k.paint.fill(col[0]))
                c.drawLine(0f, -len * 0.04f, 0f, -len * 0.9f, k.paint.line(mix(col[0], 0xFFFFFFFF.toInt(), 0.35f), s * 0.02f))
                c.restore()
            }
            val br = s * 0.105f
            for ((dx, dy) in listOf(-1f to 0.7f, 1f to 0.7f, 0f to -0.8f)) {
                val x = bx + dx * br * 0.95f; val y = by + dy * br * 0.95f - br * 0.3f
                c.drawCircle(x, y, br, k.paint.fill(col[1]))
                c.drawCircle(x - br * 0.3f, y - br * 0.3f, br * 0.28f, k.paint.fill(0x66FFFFFF))
            }
        },
        DecorShape("bauble", "Bauble", "Christmas", 0.78f, listOf("Ball", "Cap"), listOf(red, gold)) { k, c, l, t, r, b, col ->
            val d = min(r - l, (b - t) * 0.82f); val cx = (l + r) / 2; val cy = b - d / 2
            k.rect.set(cx - d * 0.13f, cy - d / 2 - d * 0.17f, cx + d * 0.13f, cy - d / 2 + d * 0.04f)
            c.drawRoundRect(k.rect, d * 0.04f, d * 0.04f, k.paint.fill(col[1]))
            c.drawCircle(cx, cy - d / 2 - d * 0.2f, d * 0.07f, k.paint.line(col[1], d * 0.03f))
            c.drawCircle(cx, cy, d / 2, k.paint.fill(col[0]))
            k.paint.fill(fx(col[1], 0.9f)); k.rect.set(cx - d / 2 * 0.92f, cy - d * 0.05f, cx + d / 2 * 0.92f, cy + d * 0.05f)
            c.save(); k.path.rewind(); k.path.addOval(Rect(cx - d / 2, cy - d / 2, cx + d / 2, cy + d / 2)); c.clipPath(k.path); c.drawRect(k.rect, k.paint); c.restore()
            ellipse(k, c, cx - d * 0.2f, cy - d * 0.22f, d * 0.09f, d * 0.15f, k.paint.fill(0x55FFFFFF))
        },
        DecorShape("xstar", "Gold star", "Christmas", 1f, listOf("Star", "Edge"), listOf(gold, ColorRef.fixed(0xFFB8860B.toInt()))) { k, c, l, t, r, b, col ->
            val s = min(r - l, b - t) / 2; val cx = (l + r) / 2; val cy = (t + b) / 2 + s * 0.06f
            star(k.path, cx, cy, s, s * 0.45f); c.drawPath(k.path, k.paint.fill(col[0]))
            for (i in 0 until 5) { // lit facets
                val a1 = -PI / 2 + i * 2 * PI / 5; val a2 = a1 + PI / 5
                k.path2.rewind(); k.path2.moveTo(cx, cy)
                k.path2.lineTo(cx + (cos(a1) * s).toFloat(), cy + (sin(a1) * s).toFloat())
                k.path2.lineTo(cx + (cos(a2) * s * 0.45f).toFloat(), cy + (sin(a2) * s * 0.45f).toFloat()); k.path2.close()
                c.drawPath(k.path2, k.paint.fill(0x33FFFFFF))
            }
            c.drawPath(k.path, k.paint.line(col[1], s * 0.05f))
        },
        DecorShape("tree", "Tree", "Christmas", 0.8f, listOf("Needles", "Baubles", "Star"), listOf(green, red, gold)) { k, c, l, t, r, b, col ->
            val w = r - l; val h = b - t; val cx = (l + r) / 2
            val trunkH = h * 0.1f; val top = t + h * 0.1f; val base = b - trunkH
            k.rect.set(cx - w * 0.07f, base - 1f, cx + w * 0.07f, b); c.drawRect(k.rect, k.paint.fill(0xFF6D4C41.toInt()))
            for (i in 0 until 3) {
                val y0 = top + (base - top) * (i * 0.27f); val y1 = top + (base - top) * (0.45f + i * 0.275f); val half = w * (0.26f + i * 0.12f)
                k.path.rewind(); k.path.moveTo(cx, y0); k.path.lineTo(cx + half, y1); k.path.quadraticTo(cx, y1 + h * 0.03f, cx - half, y1); k.path.close()
                c.drawPath(k.path, k.paint.fill(mix(col[0], 0xFF000000.toInt(), 0.12f * (2 - i) * 0.5f)))
            }
            for ((x, y) in listOf(0.42f to 0.46f, 0.62f to 0.62f, 0.34f to 0.74f, 0.56f to 0.82f, 0.5f to 0.32f)) c.drawCircle(l + w * x, t + h * y, w * 0.035f, k.paint.fill(col[1]))
            star(k.path, cx, t + h * 0.065f, w * 0.1f, w * 0.045f); c.drawPath(k.path, k.paint.fill(col[2]))
        },
        DecorShape("snowcap", "Snow cap", "Christmas", 0f, listOf("Snow", "Edge"), listOf(ice, iceEdge)) { k, c, l, t, r, b, col ->
            val w = r - l; val h = b - t
            val n = max(3, (w / (h * 0.95f)).toInt()); val sw = w / n
            val base = t + h * 0.42f
            val depth = floatArrayOf(0.58f, 1f, 0.7f, 0.9f, 0.5f, 0.8f)
            val p = k.path; p.rewind(); p.moveTo(l, t); p.lineTo(r, t); p.lineTo(r, base)
            for (i in n - 1 downTo 0) {
                val x1 = l + sw * i; val x0 = x1 + sw; val dp = h * 0.58f * depth[i % depth.size]
                p.cubicTo(x0 - sw * 0.05f, base + dp * 1.25f, x1 + sw * 0.05f, base + dp * 1.25f, x1, base)
            }
            p.close()
            c.drawPath(p, k.paint.fill(col[0]))
            k.paint.line(fx(col[1], 0.8f), max(1f, h * 0.035f)); k.paint.strokeJoin = StrokeJoin.Round
            c.save(); k.rect.set(l - 4f, t + h * 0.15f, r + 4f, b + 4f); c.clipRect(k.rect); c.drawPath(p, k.paint); c.restore()
        },
        DecorShape("lights", "String lights", "Christmas", 0f, listOf("Wire", "Bulb 1", "Bulb 2", "Bulb 3", "Bulb 4"),
            listOf(ColorRef.fixed(0xFF2B2B2B.toInt()), red, gold, green, ColorRef.fixed(0xFF2F7DD1.toInt()))) { k, c, l, t, r, b, col ->
            val w = r - l; val h = b - t
            val seg = max(h * 2.6f, 8f); val n = max(1, (w / seg).roundToInt()); val sw = w / n
            val y0 = t + h * 0.06f; val sag = h * 0.34f
            k.path.rewind(); k.path.moveTo(l, y0)
            for (i in 0 until n) k.path.quadraticTo(l + sw * (i + 0.5f), y0 + sag * 2f, l + sw * (i + 1), y0)
            c.drawPath(k.path, k.paint.line(col[0], max(1f, h * 0.035f)))
            var ci = 0
            for (i in 0 until n) for (u in floatArrayOf(0.28f, 0.72f)) {
                val xa = l + sw * i; val xb = xa + sw
                val x = xa + sw * u; val uu = u
                val y = (1 - uu) * (1 - uu) * y0 + 2 * (1 - uu) * uu * (y0 + sag * 2f) + uu * uu * y0
                val bc = col[1 + (ci++ % 4)]
                val bw = h * 0.2f; val bh = h * 0.42f
                k.rect.set(x - bw * 0.32f, y, x + bw * 0.32f, y + bh * 0.2f); c.drawRoundRect(k.rect, 2f, 2f, k.paint.fill(0xFF3A3A3A.toInt()))
                val cy = y + bh * 0.2f + bh * 0.4f
                k.paint.shader = RadialGradientShader(Offset(x, cy), bh * 1.1f, listOf(Color(fx(bc, 0.45f)), Color(0x00000000)), null, TileMode.Clamp); k.paint.style = PaintingStyle.Fill
                c.drawCircle(x, cy, bh * 1.1f, k.paint); k.paint.shader = null
                ellipse(k, c, x, cy, bw / 2, bh * 0.52f, k.paint.fill(bc))
                ellipse(k, c, x - bw * 0.14f, cy - bh * 0.14f, bw * 0.1f, bh * 0.14f, k.paint.fill(0x88FFFFFF.toInt()))
            }
        },
        DecorShape("candy", "Candy stripe", "Christmas", 0f, listOf("Stripe", "Base"), listOf(red, ColorRef.fixed(0xFFFFFFFF.toInt()))) { k, c, l, t, r, b, col ->
            val h = b - t; k.rect.set(l, t, r, b)
            c.save(); k.path.rewind(); k.path.addRoundRect(RoundRect(k.rect.left, k.rect.top, k.rect.right, k.rect.bottom, h / 2, h / 2)); c.clipPath(k.path)
            c.drawRect(k.rect, k.paint.fill(col[1]))
            val step = h * 1.5f; k.paint.fill(col[0]); var x = l - h
            while (x < r + h) {
                k.path2.rewind(); k.path2.moveTo(x, b); k.path2.lineTo(x + h, t); k.path2.lineTo(x + h + step / 2, t); k.path2.lineTo(x + step / 2, b); k.path2.close()
                c.drawPath(k.path2, k.paint); x += step
            }
            c.drawRect(k.rect, k.paint.fill(0x1F000000).also { it.shader = null })
            k.rect.set(l, t, r, t + h * 0.4f); c.drawRect(k.rect, k.paint.fill(0x22FFFFFF)); c.restore()
        }
    )

    fun byId(id: String): DecorShape? = all.firstOrNull { it.id == id }
    val groups: List<String> get() = all.map { it.group }.distinct()
}

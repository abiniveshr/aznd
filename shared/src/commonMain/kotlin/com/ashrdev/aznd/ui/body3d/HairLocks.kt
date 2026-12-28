package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** What a head of hair is grown from: everything but colours, which change without combing it again. */
data class HairCut(
    val style: HairStyle, val type: HairType, val length: Float, val density: Float, val fade: Float, val hairline: Float,
    val beard: BeardStyle, val beardLength: Float, val beardDensity: Float,
    /** How much wider, and fewer, the locks are than those of real hair. */
    val coarse: Float = 1f
) {
    companion object {
        /** Null when nothing is longer than what is painted on the skin. */
        fun of(c: SkinChoice, woman: Boolean): HairCut? {
            val beard = if (woman || c.stubble < 0.02f) 0f else c.beardLength.coerceIn(0f, 1f)
            val hair = c.hairLength.coerceIn(0f, 1f)
            // an old game had very short hair only as a picture on the head
            val least = if (c.render == RenderStyle.PS2) 0.16f else 0.02f
            if (hair < least && beard < 0.02f) return null
            return HairCut(
                c.hairStyle, c.hairType, if (hair < least) 0f else hair, c.hairDensity.coerceIn(0f, 1f), c.hairFade.coerceIn(0f, 1f), c.look.hairline.coerceIn(0f, 1f),
                c.look.beard, if (beard < 0.02f) 0f else beard, c.stubble.coerceIn(0f, 1f), c.render.locks
            )
        }
    }
}

/**
 * Hair as locks: strips that are rounded across, grow out of the skin, are combed over the head and hang down from it. In the space of the model.
 * [along] is where a strand goes to and a number of its lock, [across] goes from -1 to 1 over a lock and from 0 at the root to 1 at the tip, [depth] is how much
 * light comes to it and how long the lock is in metres.
 */
class HairLocks(val positions: FloatArray, val normals: FloatArray, val along: FloatArray, val across: FloatArray, val depth: FloatArray, val triangles: IntArray) {
    val count: Int get() = positions.size / 3

    internal companion object {
        /** Combs [cut] over [figure]. [beard] is how much of a beard grows at every vertex of the skin. */
        fun grow(asset: SkinAsset, figure: SkinFigure, cut: HairCut, beard: FloatArray): HairLocks = HairComb(asset, figure, cut, beard).grow()

        /** The longest hair and beard, m. */
        /** The hair of the body, one strip for two or three of them; null when there is none. */
        fun fuzz(asset: SkinAsset, figure: SkinFigure, hair: BodyHair): HairLocks? =
            if (hair.none) null else HairComb(asset, figure, HairCut(HairStyle.NATURAL, HairType.WAVY, 0f, 1f, 0f, 0f, BeardStyle.FULL, 0f, 0f), FloatArray(0)).body(hair).takeIf { it.count > 0 }

        const val LONGEST = 0.34f
        const val LONGEST_BEARD = 0.11f
    }
}

private class HairComb(private val asset: SkinAsset, private val figure: SkinFigure, private val cut: HairCut, private val beard: FloatArray) {
    private val rest = asset.rest
    private val skin = figure.positions
    private val up = figure.normals
    private val random = Random(7)

    // the skin that hair can lie on, sorted into cells
    private val cells = HashMap<Int, IntArray>()

    private var points = FloatArray(60000)
    private var facing = FloatArray(60000)
    private var ways = FloatArray(80000)
    private var spots = FloatArray(40000)
    private var lights = FloatArray(40000)
    private var faces = IntArray(180000)
    private var vertices = 0
    private var corners = 0

    init {
        val lists = HashMap<Int, ArrayList<Int>>()
        for (v in 0 until asset.count) {
            if (asset.eye[v] || rest[v * 3 + 2] < LOWEST) continue
            lists.getOrPut(key(cell(skin[v * 3]), cell(skin[v * 3 + 1]), cell(skin[v * 3 + 2]))) { ArrayList() }.add(v)
        }
        for ((k, l) in lists) cells[k] = l.toIntArray()
    }

    private fun cell(a: Float) = floor(a / CELL).toInt() + 512
    private fun key(x: Int, y: Int, z: Int) = (x * 1024 + y) * 1024 + z

    /** The vertex of the skin next to a place, or -1 when there is none within about [CELL]. */
    private fun nearest(x: Float, y: Float, z: Float): Int {
        val i = cell(x)
        val j = cell(y)
        val k = cell(z)
        var best = -1
        var least = Float.MAX_VALUE
        for (a in i - 1..i + 1) for (b in j - 1..j + 1) for (c in k - 1..k + 1) {
            val list = cells[key(a, b, c)] ?: continue
            for (v in list) {
                val d = (skin[v * 3] - x).let { it * it } + (skin[v * 3 + 1] - y).let { it * it } + (skin[v * 3 + 2] - z).let { it * it }
                if (d < least) {
                    least = d
                    best = v
                }
            }
        }
        return best
    }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** The hairline from the forehead over the temple, down before the ear, round it and down to the nape. */
    private fun line(y: Float, x: Float): Float {
        fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
        return when {
            y < -0.076f -> 1.656f + 0.004f * exp(-((x - 0.042f) / 0.012f).let { it * it })
            y < -0.054f -> mix(1.656f, 1.634f, (y + 0.076f) / 0.022f)
            y < -0.041f -> mix(1.634f, 1.574f, (y + 0.054f) / 0.013f)
            y < -0.020f -> 1.574f
            y < -0.012f -> mix(1.574f, 1.603f, (y + 0.020f) / 0.008f)
            y < 0.022f -> 1.606f
            y < 0.044f -> mix(1.606f, 1.572f, (y - 0.022f) / 0.022f)
            else -> mix(1.572f, 1.545f, ((y - 0.044f) / 0.026f).coerceIn(0f, 1f))
        }
    }

    /** How far a place of the resting skin is inside the hair of the head, m. */
    private fun inside(x: Float, y: Float, z: Float): Float {
        val a = abs(x)
        return z - line(y, a) - 0.030f * cut.hairline * exp(-(max(y + 0.098f, 0f) / 0.055f).pow(4)) * (0.55f + 0.9f * ease((a - 0.012f) / 0.028f))
    }

    /** How much of the chosen beard grows at a vertex. */
    private fun bearded(v: Int): Float {
        val x = abs(rest[v * 3])
        val y = rest[v * 3 + 1]
        val z = rest[v * 3 + 2]
        val over = ease((z - 1.5325f) / 0.004f) * (1f - ease((x - 0.026f) / 0.008f))
        val chin = (1f - ease((z - 1.529f) / 0.0045f)) * (1f - ease((x - 0.021f) / 0.008f)) * ease((-y - 0.045f) / 0.015f)
        val strip = ease((y + 0.050f) / 0.007f) * (1f - ease((y + 0.022f) / 0.010f)) * ease((z - 1.500f) / 0.012f) * (1f - ease((z - 1.562f) / 0.040f)) * ease((x - 0.045f) / 0.010f)
        val s = cut.beard
        val all = max(ease((beard[v] - 0.25f) / 0.6f) * (over * s.moustache + chin * s.chin + (1f - over) * (1f - chin) * s.cheeks), strip * s.sides)
        // none on the lips
        val dx = max(x - 0.017f, 0f)
        val dz = z - 1.531f
        return if (z < 1.545f && y < -0.075f && sqrt(dx * dx + dz * dz) < 0.0105f) 0f else all
    }

    fun grow(): HairLocks {
        if (cut.length > 0f) scalp()
        if (cut.beardLength > 0f) chin()
        return HairLocks(
            points.copyOf(vertices * 3), facing.copyOf(vertices * 3), ways.copyOf(vertices * 4), spots.copyOf(vertices * 2), lights.copyOf(vertices * 2), faces.copyOf(corners)
        )
    }

    /** Calls [root] with a vertex, a place on the skin and its place at rest, [count] times, spread evenly over where [much] of a vertex is more than nothing. */
    private fun sow(count: Int, much: (Int) -> Float, above: Float = HEAD, root: (v: Int, at: FloatArray, still: FloatArray) -> Unit) {
        val t = figure.mesh.triangles
        val weight = FloatArray(asset.count) { if (rest[it * 3 + 2] < above || asset.eye[it]) 0f else much(it) }
        val sums = FloatArray(t.size / 3)
        var whole = 0f
        for (i in sums.indices) {
            val a = t[i * 3]
            val b = t[i * 3 + 1]
            val c = t[i * 3 + 2]
            if (a < asset.count && b < asset.count && c < asset.count) {
                val w = (weight[a] + weight[b] + weight[c]) / 3f
                if (w > 0f) whole += w * area(a, b, c)
            }
            sums[i] = whole
        }
        if (whole <= 0f) return
        var i = 0
        val at = FloatArray(3)
        val still = FloatArray(3)
        for (n in 0 until count) {
            val want = (n + random.nextFloat()) / count * whole
            while (i < sums.size - 1 && sums[i] < want) i++
            var f = random.nextFloat()
            var g = random.nextFloat()
            if (f + g > 1f) {
                f = 1f - f
                g = 1f - g
            }
            val a = t[i * 3]
            val b = t[i * 3 + 1]
            val c = t[i * 3 + 2]
            for (k in 0..2) {
                at[k] = skin[a * 3 + k] * (1f - f - g) + skin[b * 3 + k] * f + skin[c * 3 + k] * g
                still[k] = rest[a * 3 + k] * (1f - f - g) + rest[b * 3 + k] * f + rest[c * 3 + k] * g
            }
            root(a, at, still)
        }
    }

    private fun area(a: Int, b: Int, c: Int): Float {
        val ux = rest[b * 3] - rest[a * 3]
        val uy = rest[b * 3 + 1] - rest[a * 3 + 1]
        val uz = rest[b * 3 + 2] - rest[a * 3 + 2]
        val vx = rest[c * 3] - rest[a * 3]
        val vy = rest[c * 3 + 1] - rest[a * 3 + 1]
        val vz = rest[c * 3 + 2] - rest[a * 3 + 2]
        val x = uy * vz - uz * vy
        val y = uz * vx - ux * vz
        val z = ux * vy - uy * vx
        return sqrt(x * x + y * y + z * z) / 2f
    }

    private fun scalp() {
        val type = cut.type
        val longest = HairLocks.LONGEST * cut.length.pow(1.7f) + 0.004f
        // cut sides are a thing of short hair
        val fade = cut.fade * (1f - ease((longest - 0.07f) / 0.06f))
        val wide = (type.locks * (0.75f + 0.25f * ease(longest / 0.12f))).coerceAtMost(0.0022f + 0.22f * longest)
        val asked = (LAYERS * SCALP / (wide * min(longest, 0.16f) * 0.75f)).coerceIn(1500f, MOST.toFloat()) * (0.35f + 0.65f * cut.density)
        val much = allowed(asked, longest * 0.8f, MOST_FACES)
        // fewer locks are wider ones
        val wider = sqrt(asked / much).coerceAtMost(1.6f)
        sow((much / cut.coarse).roundToInt(), { v ->
            val i = inside(rest[v * 3], rest[v * 3 + 1], rest[v * 3 + 2])
            if (i > 0.0005f) 1f + 1.6f * (1f - ease((i - 0.004f) / 0.012f)) else 0f
        }) { v, at, q ->
            val i = inside(q[0], q[1], q[2])
            val low = 1f - ease((q[2] - 1.612f) / 0.060f)
            val edge = 0.45f + 0.55f * ease(i / 0.022f)
            val length = longest * (1f - 0.88f * fade * low) * edge * (0.78f + 0.34f * random.nextFloat())
            if (i > 0f && length > 0.0025f) lock(v, at, q, length, wide * (0.45f + 0.55f * ease(i / 0.020f)) * (0.70f + 0.6f * random.nextFloat()) * wider * cut.coarse, false)
        }
    }

    private fun chin() {
        val longest = HairLocks.LONGEST_BEARD * cut.beardLength.pow(1.5f) + 0.004f
        val wide = min(0.0040f, 0.0014f + 0.075f * longest)
        val asked = (4.5f * 0.020f / (wide * min(longest, 0.05f) * 0.7f)).coerceIn(1200f, 3200f) * (0.25f + 0.75f * cut.beardDensity)
        val much = allowed(asked, longest * 0.6f, MOST_FACES * 0.35f)
        val wider = sqrt(asked / much).coerceAtMost(1.6f)
        sow((much / cut.coarse).roundToInt(), { bearded(it) }) { v, at, q ->
            val side = ease((abs(q[0]) - 0.030f) / 0.028f)
            val lip = q[2] > 1.5325f && abs(q[0]) < 0.034f
            // the sides are kept shorter than the chin, and the moustache off the mouth
            val length = (longest * (1f - 0.65f * side)).let { if (lip) min(it, 0.011f) else it } * (0.75f + 0.4f * random.nextFloat()) * (0.5f + 0.5f * bearded(v))
            lock(v, at, q, length, wide * (0.75f + 0.5f * random.nextFloat()) * wider * cut.coarse, true)
        }
    }

    /** Hair of the body: single thin strips, each bent once towards where hair lies there. */
    fun body(hair: BodyHair): HairLocks {
        fun at(v: Int) = BodyHairMap.much(rest[v * 3], rest[v * 3 + 1], rest[v * 3 + 2], figure.normals[v * 3], figure.normals[v * 3 + 1], hair)
        val many = 4500f * (hair.chest + hair.belly) + 4500f * hair.arms + 14000f * hair.legs + 1500f * hair.armpits
        sow(many.roundToInt(), ::at, 0.10f) { v, p, q ->
            val much = at(v)
            val lift = 0.35f + 0.5f * random.nextFloat()
            val kind = BodyHairMap.length(q[0], q[1], q[2])
            val length = 0.035f * (0.25f + 0.75f * hair.length) * kind * (0.55f + 0.6f * random.nextFloat()) * (0.6f + 0.4f * min(1f, much * 1.6f))
            val steps = 3
            BodyHairMap.way(q[0], q[1], q[2], way)
            val nx = up[v * 3]
            val ny = up[v * 3 + 1]
            val nz = up[v * 3 + 2]
            // tousled, the more the longer it is
            for (k in 0..2) way[k] += (random.nextFloat() - 0.5f) * 1.1f
            flat(nx, ny, nz)
            val curl = (random.nextFloat() - 0.5f) * 1.6f
            var x = p[0]
            var y = p[1]
            var z = p[2]
            for (i in 0..steps) {
                val s = i.toFloat() / steps
                path[i * 3] = x
                path[i * 3 + 1] = y
                path[i * 3 + 2] = z
                out[i * 3] = nx
                out[i * 3 + 1] = ny
                out[i * 3 + 2] = nz
                val step = length / steps
                val high = lift * (1f - 1.5f * s)
                // sideways, for the curl
                val sx = way[1] * nz - way[2] * ny
                val sy = way[2] * nx - way[0] * nz
                val sz = way[0] * ny - way[1] * nx
                x += (way[0] + nx * high + sx * curl * s) * step
                y += (way[1] + ny * high + sy * curl * s) * step
                z += (way[2] + nz * high + sz * curl * s) * step
            }
            strip(steps, length, 0.00095f, 1f, random.nextFloat(), false)
        }
        return HairLocks(
            points.copyOf(vertices * 3), facing.copyOf(vertices * 3), ways.copyOf(vertices * 4), spots.copyOf(vertices * 2), lights.copyOf(vertices * 2), faces.copyOf(corners)
        )
    }

    private val way = FloatArray(3)

    /** Where hair is combed at a place of the resting skin, not yet along the skin. */
    private fun combed(x: Float, y: Float, z: Float, length: Float, beard: Boolean) {
        val side = if (x < 0f) -1f else 1f
        val a = abs(x)
        if (beard) {
            val lip = z > 1.5325f && a < 0.034f && y < -0.06f
            if (lip) put(side * min(1f, a / 0.010f) * 0.9f, 0.1f, -0.55f) else put(-side * 0.12f * ease((a - 0.02f) / 0.03f), -0.10f, -1f)
            return
        }
        val dx = x - 0.010f
        val dy = y - 0.048f
        val r = sqrt(dx * dx + dy * dy) + 1e-4f
        val low = ease((1.700f - z) / 0.055f)
        // all around the whorl at the back of the crown
        var nx = dx / r
        var ny = dy / r
        var nz = -0.5f - low
        val back = ease((y - 0.030f) / 0.040f)
        // over the forehead the way back goes up
        val brow = ease((-y - 0.045f) / 0.030f) * (1f - ease((a - 0.030f) / 0.030f))
        when (cut.style) {
            HairStyle.NATURAL -> {}
            HairStyle.FORWARD -> {
                nx = nx * 0.35f
                ny = ny * back - (1f - back) * (1f - 0.55f * low)
            }
            HairStyle.SWEPT_BACK -> {
                nx = x * 3f
                ny = 1f
                nz = -0.75f * low * (1f - brow) + 0.8f * brow
            }
            HairStyle.SIDE_PART, HairStyle.MIDDLE_PART -> {
                val part = if (cut.style == HairStyle.SIDE_PART) 0.034f else 0f
                val to = if (x < part) -1f else 1f
                nx = nx * back + to * (1f - back) * (1f - 0.55f * low)
                ny = ny * back + (1f - back) * (0.35f * ease((-y - 0.02f) / 0.05f) + 0.45f * low)
            }
            HairStyle.UP -> {
                nx = x * 4f
                ny = 0.9f
                nz = -1.4f * low * (1f - brow) + 0.8f * brow
            }
        }
        // long hair does not hang into the face
        val face = ease((-y - 0.035f) / 0.030f) * ease((length - 0.055f) / 0.05f)
        val away = cut.style == HairStyle.SIDE_PART || cut.style == HairStyle.MIDDLE_PART || cut.style == HairStyle.NATURAL
        if (away || z < 1.640f) {
            nx += face * side * (0.5f + 1.2f * (1f - ease(a / 0.06f)))
            ny = ny * (1f - 0.8f * face) + 0.9f * face
        }
        put(nx, ny, nz)
    }

    private fun put(x: Float, y: Float, z: Float) {
        val l = 1f / max(1e-5f, sqrt(x * x + y * y + z * z))
        way[0] = x * l
        way[1] = y * l
        way[2] = z * l
    }

    /** Turns the way along the skin that faces ([x], [y], [z]). */
    private fun flat(x: Float, y: Float, z: Float) {
        val into = way[0] * x + way[1] * y + way[2] * z
        put(way[0] - x * into, way[1] - y * into, way[2] - z * into)
    }

    private val path = FloatArray((MOST_STEPS + 1) * 3)
    private val out = FloatArray((MOST_STEPS + 1) * 3)

    /** A number between -1 and 1 that is nearly the same for places next to each other. */
    private fun drift(x: Float, y: Float, z: Float, seed: Float): Float =
        (sin(x * 83f + seed) + sin(y * 97f + 2.1f * seed + 1.3f) + sin(z * 89f + 0.7f * seed + 4.2f) + sin((x + y - z) * 151f + seed)) / 4f

    private fun stepsOf(length: Float): Int {
        val type = cut.type
        return max((2.5f + length * 42f).roundToInt(), (length * type.turns * type.fine).roundToInt()).coerceIn(3, if (type.width > 0f) MOST_STEPS else 12)
    }

    /** How many of [many] locks of this [length] there may be for [most] triangles. */
    private fun allowed(many: Float, length: Float, most: Float): Float = min(many, most / (stepsOf(length) * if (cut.type.width > 0f) 2 else 4))

    private fun lock(root: Int, at: FloatArray, q: FloatArray, length: Float, wide: Float, beard: Boolean) {
        val type = cut.type
        val curl = if (beard) type.width * 0.45f else type.width
        val steps = stepsOf(length)
        val step = length / steps
        // the upper of the layers that lie over each other
        val layer = random.nextFloat()
        val short = 1f - ease((length - 0.008f) / 0.030f)
        val lift = if (beard) 0.45f + 0.35f * type.stands else (cut.style.lift * (if (cut.style == HairStyle.UP) 1f - 0.75f * ease((1.695f - q[2]) / 0.040f) else 1f) + 0.55f * short) + type.stands
        val volume = if (beard) 0.0015f + 0.10f * length else (0.0025f + 0.075f * length).coerceAtMost(0.013f) * (1f + 0.9f * type.stands)
        val bounce = if (beard) 0.7f else type.stands
        var x = at[0]
        var y = at[1]
        var z = at[2]
        combed(q[0], q[1], q[2], length, beard)
        val nx0 = up[root * 3]
        val ny0 = up[root * 3 + 1]
        val nz0 = up[root * 3 + 2]
        flat(nx0, ny0, nz0)
        val stray = 0.10f + 0.20f * short + 0.15f * type.stands
        var dx = way[0] + nx0 * lift + drift(q[0], q[1], q[2], 3f) * 0.25f + (random.nextFloat() - 0.5f) * stray * 2f
        var dy = way[1] + ny0 * lift + drift(q[0], q[1], q[2], 9f) * 0.25f + (random.nextFloat() - 0.5f) * stray * 2f
        var dz = way[2] + nz0 * lift + (random.nextFloat() - 0.5f) * stray * 2f
        var made = steps
        path[0] = x - nx0 * 0.0008f
        path[1] = y - ny0 * 0.0008f
        path[2] = z - nz0 * 0.0008f
        out[0] = nx0
        out[1] = ny0
        out[2] = nz0
        for (i in 1..steps) {
            val l = step / max(1e-5f, sqrt(dx * dx + dy * dy + dz * dz))
            x += dx * l
            y += dy * l
            z += dz * l
            val s = i.toFloat() / steps
            val gone = s * length
            val near = nearest(x, y, z)
            var ox = out[i * 3 - 3]
            var oy = out[i * 3 - 2]
            var oz = out[i * 3 - 1]
            var held = 0f
            if (near >= 0) {
                val px = up[near * 3]
                val py = up[near * 3 + 1]
                val pz = up[near * 3 + 2]
                val off = (x - skin[near * 3]) * px + (y - skin[near * 3 + 1]) * py + (z - skin[near * 3 + 2]) * pz
                val clear = 0.0006f + volume * (0.35f + 0.65f * layer) * ease(gone / 0.020f)
                if (off < clear) {
                    x += px * (clear - off)
                    y += py * (clear - off)
                    z += pz * (clear - off)
                }
                held = 1f - ease((off - clear) / 0.020f)
                ox = ox * 0.4f + px * 0.6f
                oy = oy * 0.4f + py * 0.6f
                oz = oz * 0.4f + pz * 0.6f
                val rx = rest[near * 3]
                val ry = rest[near * 3 + 1]
                val rz = rest[near * 3 + 2]
                // a fringe ends over the brows
                if (!beard && cut.style == HairStyle.FORWARD && ry < -0.070f && abs(rx) < 0.052f && rz < 1.628f + 0.010f * layer && i > 2) {
                    made = i - 1
                    break
                }
                combed(rx, ry, rz, length, beard)
                flat(px, py, pz)
                val scalp = held * (if (beard) 0.5f else 0.55f) * (1f - 0.75f * min(1f, bounce)) * if (rz > 1.50f) 1f else 0.25f
                val on = l / step
                dx = dx * on * (1f - scalp) + way[0] * scalp
                dy = dy * on * (1f - scalp) + way[1] * scalp
                dz = dz * on * (1f - scalp) + way[2] * scalp
            } else {
                val on = l / step
                dx *= on
                dy *= on
                dz *= on
            }
            dz -= (0.05f + 1.5f * ease(gone / 0.10f)) * (1f - 0.65f * min(1f, bounce)) * (if (cut.style == HairStyle.UP && !beard) 0.25f else 1f) * step / 0.024f
            val o = 1f / max(1e-5f, sqrt(ox * ox + oy * oy + oz * oz))
            out[i * 3] = ox * o
            out[i * 3 + 1] = oy * o
            out[i * 3 + 2] = oz * o
            path[i * 3] = x
            path[i * 3 + 1] = y
            path[i * 3 + 2] = z
        }
        if (made < 2) return
        val number = random.nextFloat()
        val phase = drift(q[0], q[1], q[2], 21f) * 5f + number * type.loose
        if (curl > 0f) wind(made, length, curl * (0.75f + 0.5f * number), type.turns * (0.9f + 0.2f * number), phase, type.round)
        strip(made, length, wide, layer, number, beard)
    }

    /** Lets the path turn around where it was, wider towards the tip. */
    private fun wind(steps: Int, length: Float, width: Float, turns: Float, phase: Float, round: Float) {
        val old = path.copyOf((steps + 1) * 3)
        for (i in 1..steps) {
            val a = (i - 1) * 3
            val b = min(i + 1, steps) * 3
            var tx = old[b] - old[a]
            var ty = old[b + 1] - old[a + 1]
            var tz = old[b + 2] - old[a + 2]
            val l = 1f / max(1e-6f, sqrt(tx * tx + ty * ty + tz * tz))
            tx *= l
            ty *= l
            tz *= l
            val ox = out[i * 3]
            val oy = out[i * 3 + 1]
            val oz = out[i * 3 + 2]
            val sx = ty * oz - tz * oy
            val sy = tz * ox - tx * oz
            val sz = tx * oy - ty * ox
            val gone = i.toFloat() / steps * length
            val turn = 2f * PI.toFloat() * (gone * turns) + phase
            val much = width * ease(gone / (0.35f / turns + 0.004f))
            val c = sin(turn) * much
            // never into the head
            val d = (cos(turn) + 1f) * much * round
            path[i * 3] = old[i * 3] + sx * c + ox * d
            path[i * 3 + 1] = old[i * 3 + 1] + sy * c + oy * d
            path[i * 3 + 2] = old[i * 3 + 2] + sz * c + oz * d
        }
    }

    private fun room(steps: Int) {
        val v = vertices + (steps + 1) * 3
        if (v * 3 > points.size) {
            points = points.copyOf(points.size * 2)
            facing = facing.copyOf(facing.size * 2)
            ways = ways.copyOf(ways.size * 2)
            spots = spots.copyOf(spots.size * 2)
            lights = lights.copyOf(lights.size * 2)
        }
        if (corners + steps * 12 > faces.size) faces = faces.copyOf(faces.size * 2)
    }

    /** From one edge of a lock to the next vertex across: those that turn have only two, since they are round by themselves. */
    private val across = if (cut.type.width > 0f) 2 else 1

    /** A strip along the path, higher in its middle where it has one. */
    private fun strip(steps: Int, length: Float, wide: Float, layer: Float, number: Float, beard: Boolean) {
        room(steps)
        val first = vertices
        for (i in 0..steps) {
            val a = max(i - 1, 0) * 3
            val b = min(i + 1, steps) * 3
            var tx = path[b] - path[a]
            var ty = path[b + 1] - path[a + 1]
            var tz = path[b + 2] - path[a + 2]
            val l = 1f / max(1e-6f, sqrt(tx * tx + ty * ty + tz * tz))
            tx *= l
            ty *= l
            tz *= l
            val ox = out[i * 3]
            val oy = out[i * 3 + 1]
            val oz = out[i * 3 + 2]
            var sx = ty * oz - tz * oy
            var sy = tz * ox - tx * oz
            var sz = tx * oy - ty * ox
            val m = sqrt(sx * sx + sy * sy + sz * sz)
            if (m < 0.05f) {
                // it stands straight up: across is the way it went before, or any
                sx = if (i > 0) facingSide[0] else oy
                sy = if (i > 0) facingSide[1] else -ox
                sz = if (i > 0) facingSide[2] else 0.01f
            }
            val w = 1f / max(1e-6f, sqrt(sx * sx + sy * sy + sz * sz))
            sx *= w
            sy *= w
            sz *= w
            facingSide[0] = sx
            facingSide[1] = sy
            facingSide[2] = sz
            val nx = sy * tz - sz * ty
            val ny = sz * tx - sx * tz
            val nz = sx * ty - sy * tx
            val v = i.toFloat() / steps
            val half = wide / 2f * (0.30f + 0.70f * ease(v / 0.22f)) * (1f - 0.80f * ease((v - 0.45f) / 0.55f))
            for (k in -1..1 step across) {
                val at = vertices++
                val high = if (k == 0) half * 0.45f else 0f
                points[at * 3] = path[i * 3] + sx * half * k + nx * high
                points[at * 3 + 1] = path[i * 3 + 1] + sy * half * k + ny * high
                points[at * 3 + 2] = path[i * 3 + 2] + sz * half * k + nz * high
                // half its own roundness, half that of the head under it, so that all locks together have one light
                val fx = nx * 0.55f + ox * 0.45f + sx * k * 0.75f
                val fy = ny * 0.55f + oy * 0.45f + sy * k * 0.75f
                val fz = nz * 0.55f + oz * 0.45f + sz * k * 0.75f
                val f = 1f / max(1e-6f, sqrt(fx * fx + fy * fy + fz * fz))
                facing[at * 3] = fx * f
                facing[at * 3 + 1] = fy * f
                facing[at * 3 + 2] = fz * f
                ways[at * 4] = tx
                ways[at * 4 + 1] = ty
                ways[at * 4 + 2] = tz
                ways[at * 4 + 3] = number
                spots[at * 2] = k.toFloat()
                spots[at * 2 + 1] = v
                lights[at * 2] = (0.45f + 0.55f * layer) * (if (beard) 0.55f + 0.45f * v else 0.45f + 0.55f * ease(v / 0.45f))
                lights[at * 2 + 1] = length
            }
            val row = if (across == 1) 3 else 2
            if (i > 0) for (k in 0 until row - 1) {
                val p = first + (i - 1) * row + k
                faces[corners++] = p
                faces[corners++] = p + 1
                faces[corners++] = p + row + 1
                faces[corners++] = p
                faces[corners++] = p + row + 1
                faces[corners++] = p + row
            }
        }
    }

    private val facingSide = FloatArray(3)

    private companion object {
        const val CELL = 0.016f

        /** Hair can lie on everything above this height of the resting body, and grows above the other. */
        const val LOWEST = 1.24f
        const val HEAD = 1.47f

        /** How often hair lies over itself, the skin it grows on in m², and the most locks. */
        const val LAYERS = 8f
        const val SCALP = 0.058f
        const val MOST = 5200
        const val MOST_STEPS = 34

        /** The triangles of the hair on the head, for a phone. */
        const val MOST_FACES = 80000f
    }
}

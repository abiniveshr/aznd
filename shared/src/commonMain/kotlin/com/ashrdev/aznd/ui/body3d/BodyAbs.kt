package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One tendinous intersection: the band of connective tissue across the muscle that holds it down to its sheath, so that the flesh above and below it stands
 * out as a block. [gap] is how wide the band is (metres). [height] is where it crosses the middle of the muscle, as a share of the way from the top of the abs (0)
 * to the pubis (1); [inner] and [outer] raise (+) or lower (-) its two ends, [bend] its middle, in metres. [from] and [to] are the part of the muscle's width
 * it covers (0 at the midline, 1 at the outer edge) and [depth] how deeply it cuts (1 = down to the base of the blocks).
 */
data class AbLine(
    val height: Float,
    val inner: Float = 0f,
    val outer: Float = 0f,
    val bend: Float = 0f,
    val wave: Float = 0f,
    val waves: Float = 1.5f,
    val from: Float = 0f,
    val to: Float = 1f,
    val depth: Float = 0.94f,
    val gap: Float = 0.0038f
)

/**
 * One block: how far it stands out compared with the others ([bulge]), how much wider (+) or narrower (-) it is at its inner and outer edge (metres), how
 * round its corners are (0 square, 1 oval) and where its highest point lies ([peak], 0 at the upper line, 1 at the lower one).
 */
data class AbBlock(val bulge: Float = 1f, val inner: Float = 0f, val outer: Float = 0f, val round: Float = 0.6f, val peak: Float = 0.56f)

/**
 * One side of the abs, top to bottom: [lines] cut the muscle into lines + 1 [blocks], the last of which is the lower section down to the pubis. Missing blocks
 * use the default one. [top] moves the upper edge (metres, + is higher), [outerEdge] the outer edge along the whole muscle (+ is wider).
 */
data class AbSide(
    val lines: List<AbLine> = DEFAULT_LEFT,
    val blocks: List<AbBlock> = DEFAULT_LEFT_BLOCKS,
    val top: Float = 0f,
    val outerEdge: Float = 0f
) {
    companion object {
        /** The upper lines rise towards the middle like the arch of the ribs, the lowest is level with the navel; no two sides are alike. */
        val DEFAULT_LEFT = listOf(
            AbLine(0.178f, inner = 0.003f, outer = -0.006f, bend = 0.0025f, wave = 0.0022f, waves = 1.2f, depth = 0.90f),
            AbLine(0.356f, inner = 0.002f, outer = -0.003f, bend = -0.0015f, wave = 0.0024f, waves = 1.4f, depth = 0.95f),
            AbLine(0.500f, inner = 0.001f, outer = 0.002f, bend = -0.0020f, wave = 0.0010f, waves = 1.1f, depth = 0.90f)
        )
        val DEFAULT_RIGHT = listOf(
            AbLine(0.192f, inner = 0.004f, outer = -0.005f, bend = 0.0015f, wave = -0.0020f, waves = 1.3f, depth = 0.90f),
            AbLine(0.340f, inner = 0.001f, outer = -0.004f, bend = 0.0015f, wave = 0.0022f, waves = 1.1f, depth = 0.95f),
            AbLine(0.492f, inner = -0.001f, outer = 0.001f, bend = -0.0025f, wave = -0.0011f, waves = 1.4f, depth = 0.88f)
        )
        val DEFAULT_LEFT_BLOCKS = listOf(
            AbBlock(0.86f, round = 0.65f, peak = 0.62f),
            AbBlock(1.00f, round = 0.55f, peak = 0.57f),
            AbBlock(0.90f, round = 0.65f, peak = 0.55f),
            AbBlock(0.55f, round = 0.80f, peak = 0.30f)
        )
        val DEFAULT_RIGHT_BLOCKS = listOf(
            AbBlock(0.82f, round = 0.70f, peak = 0.60f),
            AbBlock(0.96f, round = 0.60f, peak = 0.54f),
            AbBlock(0.94f, round = 0.60f, peak = 0.57f),
            AbBlock(0.52f, round = 0.80f, peak = 0.32f)
        )
    }
}

/**
 * Where the intersections lie in people: share of the way from the xiphoid to the pubis (mean and standard deviation of 36 muscles, Meenakshi and Manjunath) for
 * the usual ones, and how many there are (share of 82 muscles in the same study).
 */
object AbAnatomy {
    val usual: Map<Int, Float> = mapOf(1 to 0.024f, 2 to 0.146f, 3 to 0.610f, 4 to 0.220f)
    const val MOST_LINES = 5

    /** Narrowest and widest band (metres). No measurements of it were found: these keep it a band and not a hole. */
    val gap = 0.0015f..0.0100f

    class Place(val mean: Float, val deviation: Float) {
        val range: ClosedFloatingPointRange<Float> get() = (mean - 2f * deviation).coerceAtLeast(0.03f)..(mean + 2f * deviation).coerceAtMost(0.88f)
    }

    private val first = Place(0.173f, 0.090f)
    private val second = Place(0.369f, 0.092f)
    private val navel = Place(0.525f, 0.074f)
    private val below = Place(0.670f, 0.041f)

    /** The lines of a muscle with [count] of them, top to bottom. */
    fun places(count: Int): List<Place> = when (count.coerceIn(0, MOST_LINES)) {
        0 -> emptyList()
        1 -> listOf(navel)
        2 -> listOf(Place(0.270f, 0.090f), navel)
        3 -> listOf(first, second, navel)
        4 -> listOf(first, second, navel, below)
        else -> listOf(Place(0.050f, 0.020f), Place(0.200f, 0.060f), second, navel, below)
    }
}

/** The abs of a body: each side on its own and how clearly the blocks show ([definition], 1 = default). */
data class AbShape(
    val left: AbSide = AbSide(),
    val right: AbSide = AbSide(AbSide.DEFAULT_RIGHT, AbSide.DEFAULT_RIGHT_BLOCKS),
    val definition: Float = 1f
) {
    companion object {
        /**
         * Abs with [count] intersections a side, the model's own when nothing else is given. [placement] moves each up (-1) or down (+1) to the end of its natural range, [gap] is the width of the bands,
         * [offset] how much higher the left ones sit than the right ones (metres).
         */
        fun of(count: Int, placement: List<Float> = emptyList(), gap: Float = 0.0038f, offset: Float = 0f, definition: Float = 1f): AbShape {
            val places = AbAnatomy.places(count)
            fun side(like: AbSide, up: Float): AbSide {
                val lines = places.mapIndexed { i, p ->
                    val q = (placement.getOrNull(i) ?: 0f).let { if (it.isNaN()) 0f else it.coerceIn(-1f, 1f) }
                    val middle = if (places.size == like.lines.size) like.lines[i].height else p.mean
                    val h = if (q < 0f) middle + (middle - p.range.start) * q else middle + (p.range.endInclusive - middle) * q
                    like.lines[i % like.lines.size].copy(height = h - up / LENGTH, gap = gap)
                }
                val blocks = List(places.size) { like.blocks[it.coerceAtMost(2)] } + if (places.isEmpty()) AbBlock(0.7f, round = 0.8f) else like.blocks.last()
                return like.copy(lines = lines, blocks = blocks)
            }
            return AbShape(side(AbSide(), offset / 2f), side(AbSide(AbSide.DEFAULT_RIGHT, AbSide.DEFAULT_RIGHT_BLOCKS), -offset / 2f), definition)
        }

        private const val LENGTH = 0.36f
    }
}

/**
 * The relief of the abs as a function of the place on the front of the muscle (rest pose, metres): the same for every level of detail. Every block is a dome that
 * falls away to the lines above and below it, to the midline and to the outer edge; the fibres run from line to line.
 */
internal class AbRelief(shape: AbShape) {
    private class Side(val s: AbSide) {
        val order = s.lines.sortedBy { it.height }
        val at = FloatArray(order.size)
    }

    private val left = Side(shape.left)
    private val right = Side(shape.right)

    /** Results of [at]: height of the dome (share of the full block height), of the fibres (-1..0), how far the outer edge swells sideways and how much is tendon. */
    var dome = 0f
        private set
    var fibre = 0f
        private set
    var swell = 0f
        private set
    var tendon = 0f
        private set

    fun at(x: Float, z: Float) {
        dome = 0f
        fibre = 0f
        swell = 0f
        tendon = 0f
        val side = if (x >= 0f) left else right
        val top = TOP + side.s.top
        if (z >= top + 0.03f || z <= BOTTOM) return
        val inner = lerp(GAP_Z, GAP_X, z)
        val outer = lerp(EDGE_Z, EDGE_X, z) + side.s.outerEdge
        val t = (abs(x) - inner) / (outer - inner)
        val tc = t.coerceIn(0f, 1f)
        val n = side.order.size
        val span = top - BOTTOM
        val y = 2f * tc - 1f
        var last = top
        for (i in 0 until n) {
            val l = side.order[i]
            val h = top - l.height * span + (if (y < 0f) l.inner * -y else l.outer * y) + l.bend * (1f - y * y) + l.wave * sin(2f * PI.toFloat() * l.waves * tc)
            last = minOf(h, last - MIN_BLOCK)
            side.at[i] = last
        }
        var k = 0
        while (k < n && z < side.at[k]) k++
        val hi = if (k == 0) top + 0.012f else side.at[k - 1]
        val lo = if (k == n) BOTTOM else side.at[k]
        val b = side.s.blocks.getOrElse(k) { DEFAULT_BLOCK }

        // place inside the block, -1..1 both ways, 0 at its highest point
        val v = ((hi - z) / (hi - lo)).coerceIn(0f, 1f)
        val peak = b.peak.coerceIn(0.2f, 0.8f)
        val py = if (v < peak) (peak - v) / peak else (v - peak) / (1f - peak)
        val w = outer - inner
        val s = ((abs(x) - inner + b.inner) / (w + b.inner + b.outer)).coerceIn(0f, 1f)
        val px = if (s < PEAK_ACROSS) (PEAK_ACROSS - s) / PEAK_ACROSS else (s - PEAK_ACROSS) / (1f - PEAK_ACROSS)
        // the flesh keeps its height right up to a line and then turns down to it over a short round shoulder: a groove, not a wide valley
        val up = if (k == 0) 1f else (hi - z - side.order[k - 1].gap * 0.5f)
        val down = if (k == n) 1f else (z - lo - side.order[k].gap * 0.5f)
        val turn = minOf(SHOULDER, (hi - lo) * 0.4f)
        fun near(d: Float, over: Float) = 1f - (d / over).coerceIn(0f, 1f)
        val a = if (k == 0) 0f else cut(side.order[k - 1], tc) * near(up, turn)
        val c0 = if (k == n) 0f else cut(side.order[k], tc) * near(down, turn)
        val width = w + b.inner + b.outer
        val round = 0.013f + 0.012f * b.round.coerceIn(0f, 1f)
        // the white line in the middle is held less far down than the lines across
        val beside = maxOf(0.85f * near(s * width, round * 0.8f), near((1f - s) * width, round))
        // both ways together, so that the corners are round
        val out = sqrt(maxOf(a, c0).let { it * it } + beside * beside)
        val crown = 0.66f + 0.34f * (1f - py * py) * (1f - 0.7f * px * px)
        val low = if (k == n) smooth((z - 0.885f) / 0.075f) else 1f
        dome = shoulder(1f - out) * crown * b.bulge * low * smooth((top + 0.03f - z) / 0.03f)
        swell = shoulder(1f - maxOf(a, c0)) * (1f - 0.35f * py * py) * smooth((t - 0.55f) / 0.4f) * low

        // the bundles are only hinted at here, their grain is far finer than the mesh; they end at every line
        val toLine = minOf(if (k == 0) 1f else hi - z, if (k == n) 1f else z - lo)
        val c = tc * BUNDLES + 0.37f * k + 0.16f * sin(z * 61f + k * 1.9f) + 0.10f * sin(z * 143f + tc * 5f)
        val q = c - floor(c)
        val uneven = 0.75f + 0.25f * sin(floor(c) * 2.1f + k)
        fibre = -(1f - sin(PI.toFloat() * q).pow(0.8f)) * uneven * smooth(toLine / 0.012f) * smooth(tc / 0.08f) * smooth((1f - tc) / 0.08f) * smooth((z - BOTTOM) / 0.03f)
        val cutHere = if (hi - z < z - lo) (if (k == 0) 0f else cut(side.order[k - 1], tc)) else (if (k == n) 0f else cut(side.order[k], tc))
        val near = if (hi - z < z - lo) (if (k == 0) 0f else side.order[k - 1].gap) else (if (k == n) 0f else side.order[k].gap)
        val edge = near * 0.5f + 0.0006f + 0.0004f * sin(tc * 23f + k * 2f)
        tendon = cutHere * (1f - smooth((toLine - edge) / 0.0026f))
    }

    private fun cut(l: AbLine, t: Float): Float =
        l.depth.coerceIn(0f, 1f) * smooth((t - l.from) / 0.12f + 1f) * smooth((l.to - t) / 0.12f + 1f)

    /** A quarter round: 0 at 0 with a steep start, 1 from 1 on, level there. */
    private fun shoulder(q: Float): Float {
        val u = 1f - q.coerceIn(0f, 1f)
        return sqrt(1f - u * u) * smooth(q * 5f)
    }

    private fun smooth(q: Float): Float = q.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    companion object {
        private fun lerp(zs: FloatArray, xs: FloatArray, z: Float): Float {
            if (z <= zs[0]) return xs[0]
            for (i in 1 until zs.size) if (z <= zs[i]) return xs[i - 1] + (xs[i] - xs[i - 1]) * (z - zs[i - 1]) / (zs[i] - zs[i - 1])
            return xs.last()
        }

        /** How far from the middle the abs reach at height [z]. */
        fun edge(z: Float): Float = lerp(EDGE_Z, EDGE_X, z)

        private const val TOP = 1.228f
        private const val BOTTOM = 0.868f
        private const val MIN_BLOCK = 0.018f
        private const val SHOULDER = 0.017f
        private const val PEAK_ACROSS = 0.46f
        private const val BUNDLES = 7f
        private val DEFAULT_BLOCK = AbBlock()

        /** Half the width of the gap in the middle and the distance of the outer edge from the middle, by height: the outline of the muscle in the asset. */
        private val GAP_Z = floatArrayOf(0.85f, 0.93f, 0.99f, 1.03f, 1.06f, 1.12f, 1.20f, 1.24f)
        private val GAP_X = floatArrayOf(0.0008f, 0.0010f, 0.0018f, 0.0042f, 0.0050f, 0.0046f, 0.0040f, 0.0036f)
        private val EDGE_Z = floatArrayOf(0.85f, 0.88f, 0.91f, 0.94f, 0.97f, 1.00f, 1.03f, 1.06f, 1.09f, 1.12f, 1.15f, 1.18f, 1.24f)
        private val EDGE_X = floatArrayOf(0.026f, 0.033f, 0.043f, 0.052f, 0.0585f, 0.062f, 0.0645f, 0.068f, 0.072f, 0.0755f, 0.078f, 0.0795f, 0.081f)

        /** Height of a block in metres: resting, added at full growth, and what is left of it when starved. */
        const val HEIGHT = 0.0098f
        const val GROWTH = 0.0165f
        const val LEAST = 0.0025f

        /** Depth of the valleys between the bundles, resting and added at full growth, and how far a block swells over its outer edge. */
        const val FIBRE = 0.00012f
        const val FIBRE_GROWTH = 0.0002f
        const val SWELL = 0.0025f
        const val SWELL_GROWTH = 0.0055f
    }
}

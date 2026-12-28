package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.ui.body3d.SeatNumbers.ABOVE
import com.ashrdev.aznd.ui.body3d.SeatNumbers.ARM_WIDTH
import com.ashrdev.aznd.ui.body3d.SeatNumbers.CELL
import com.ashrdev.aznd.ui.body3d.SeatNumbers.DEEPEST
import com.ashrdev.aznd.ui.body3d.SeatNumbers.DEPTH
import com.ashrdev.aznd.ui.body3d.SeatNumbers.ELBOW_CAP
import com.ashrdev.aznd.ui.body3d.SeatNumbers.ELBOW_POINT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.ELBOW_ROUND
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FADE_FROM
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FADE_MOST
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FASCIA
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FIRST
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FLOOR
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FLOOR_MOST
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FLOOR_TRUNK
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FOREARM
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FOREARM_BACK
import com.ashrdev.aznd.ui.body3d.SeatNumbers.FOREARM_FRONT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.Furrow
import com.ashrdev.aznd.ui.body3d.SeatNumbers.GROOVE
import com.ashrdev.aznd.ui.body3d.SeatNumbers.HELD
import com.ashrdev.aznd.ui.body3d.SeatNumbers.ILIOTIBIAL
import com.ashrdev.aznd.ui.body3d.SeatNumbers.KNEE_CAP
import com.ashrdev.aznd.ui.body3d.SeatNumbers.KNEE_CAP_PER_PERCENT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.KNEE_POINT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.LEG_FRONT_MAN
import com.ashrdev.aznd.ui.body3d.SeatNumbers.LEG_FRONT_WOMAN
import com.ashrdev.aznd.ui.body3d.SeatNumbers.LOOSE
import com.ashrdev.aznd.ui.body3d.SeatNumbers.LOWER_LEG
import com.ashrdev.aznd.ui.body3d.SeatNumbers.MOST_OUT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.NARROW
import com.ashrdev.aznd.ui.body3d.SeatNumbers.NONE_AT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.OUTER_THIGH_MAN
import com.ashrdev.aznd.ui.body3d.SeatNumbers.OUTER_THIGH_WOMAN
import com.ashrdev.aznd.ui.body3d.SeatNumbers.PLAIN
import com.ashrdev.aznd.ui.body3d.SeatNumbers.POINT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.PULLS
import com.ashrdev.aznd.ui.body3d.SeatNumbers.QUADRICEPS_HEADS
import com.ashrdev.aznd.ui.body3d.SeatNumbers.RIPPLE
import com.ashrdev.aznd.ui.body3d.SeatNumbers.ROUGH
import com.ashrdev.aznd.ui.body3d.SeatNumbers.SHEATHED
import com.ashrdev.aznd.ui.body3d.SeatNumbers.SLICE
import com.ashrdev.aznd.ui.body3d.SeatNumbers.SLICES
import com.ashrdev.aznd.ui.body3d.SeatNumbers.SOFT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.SPANS
import com.ashrdev.aznd.ui.body3d.SeatNumbers.STEP
import com.ashrdev.aznd.ui.body3d.SeatNumbers.SUNK
import com.ashrdev.aznd.ui.body3d.SeatNumbers.Spot
import com.ashrdev.aznd.ui.body3d.SeatNumbers.TETHERS
import com.ashrdev.aznd.ui.body3d.SeatNumbers.THIGH
import com.ashrdev.aznd.ui.body3d.SeatNumbers.TRUNK_TETHERS
import com.ashrdev.aznd.ui.body3d.SeatNumbers.TURNS
import com.ashrdev.aznd.ui.body3d.SeatNumbers.UPPER_ARM_BACK
import com.ashrdev.aznd.ui.body3d.SeatNumbers.UPPER_ARM_FRONT
import com.ashrdev.aznd.ui.body3d.SeatNumbers.WOMAN_NARROW
import com.ashrdev.aznd.ui.body3d.SeatNumbers.shows
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The numbers of [OuterSeat], in one place so that measured ones can take their place. Lengths are metres. Thickness is that of skin and fat together over the
 * point of the skin in question; it comes from [SkinThickness], whose table and the [FatSite] and [FatArea] numbers decide how thick and where.
 */
internal object SeatNumbers {
    /**
     * How much of a furrow of the muscles shows under [thick] metres of skin and fat, 0 to 1, for one [wide] metres across. The same for anyone: all shows up to
     * [BARE], and past that a wide furrow lasts longer than a narrow one.
     */
    fun shows(thick: Float, wide: Float): Float = exp(-2f * PI.toFloat() * max(0f, thick - BARE) / (REACH * wide))

    /** The thickness up to which nothing of a form is lost, and how far through fat a form reaches for its width. */
    const val BARE = 0.00202f
    const val REACH = 1.667f

    /** A kind of furrow: how wide it is between its crests on a man and on a woman, and what the depth the mesh gives it is taken times. */
    class Furrow(val man: Float, val woman: Float, val depth: Float)

    val QUADRICEPS_HEADS = Furrow(0.027f, 0.039f, 1.25f)
    val ILIOTIBIAL = Furrow(0.046f, 0.046f, 0.92f)

    /** Any other furrow. */
    val PLAIN = Furrow(0.030f, 0.030f, 1f)

    /** The forms of forearm, elbow and shoulder. */
    const val ARM_WIDTH = 0.030f

    /**
     * The fat on the whole arm from which its definition fades and at which none is left, metres. [shows] has a woman's arm smooth by 20 % body fat and surface
     * anatomy by 30 %; this lies between: soft at 18, faint at 24, none at 30, a man's triceps gone by 25. A judgement, not a fit.
     */
    const val FADE_FROM = 0.0055f
    const val NONE_AT = 0.011f
    const val FADE_MOST = 0.9f

    /** How narrow a woman's arm furrows are against a man's, so that they fade under less fat. */
    const val WOMAN_NARROW = 0.78f

    /** What of the site's own fat the skin keeps over the muscle at least, and as far as it is pushed out for that. */
    const val FLOOR = 0.65f

    /** The same on the upper back, a man's chest and the front of the lower leg, where the skin otherwise lies far nearer than measured. */
    const val FLOOR_TRUNK = 1f
    const val FLOOR_MOST = 0.030f

    /** The front of the lower leg against the calf, a man and a woman, where muscle and not the shin bone lies under it. */
    const val LEG_FRONT_MAN = 0.99f
    const val LEG_FRONT_WOMAN = 0.82f

    /** The most a finer form moves the skin, and at the knee, on the arm and on the upper back, metres. */
    const val FORM_MOST = 0.012f
    const val KNEE_FORM_MOST = 0.0035f
    const val ARM_FORM_MOST = 0.004f
    const val BACK_FORM_MOST = 0.003f

    /** What of a furrow skin alone leaves empty, what the sheath of the lower leg spans more, and what a furrow loses of its depth on the mesh, as a factor. */
    const val SPANS = 0.2f
    const val SHEATHED = 0.45f
    const val DEPTH = 1.4f

    /** As far as skin goes down between two muscles, and as far as it is drawn taut: [PULLS] vertices of about 6 mm. */
    const val DEEPEST = 0.010f
    const val PULLS = 14

    /** From how far outside a muscle is looked for. */
    const val ABOVE = 0.025f

    /** The sheath between muscle and fat. */
    const val FASCIA = 0.0006f

    /** From this thickness on the form is that of the fat, and at twice as much of the fat alone. */
    const val LOOSE = 0.011f
    const val MOST_OUT = 0.015f

    /** How far the skin is held down along a seam when nothing of it is lost. */
    const val GROOVE = 0.0030f

    /** Over what distance the steps of the net are taken out of a seam, how wide its furrow is drawn and how far from it a seam is looked for. */
    const val STEP = 0.009f
    const val NARROW = 0.006f
    const val CELL = 0.020f

    /** What of a seam's depth the skin keeps even where the muscle model has no hollow there. */
    const val HELD = 0.85f

    /*
     * Where inside a place of fat the layer is thicker or thinner (estimates, no measurements along a limb). Heights are those of the resting body, metres, and the
     * pairs after them what the layer is taken times there; between two heights it goes evenly.
     */
    val UPPER_ARM_BACK = floatArrayOf(1.105f, 0.75f, 1.170f, 0.75f, 1.200f, 1f)
    val UPPER_ARM_FRONT = floatArrayOf(1.105f, 0.7f, 1.160f, 1f)
    val FOREARM = floatArrayOf(0.880f, 0.5f, 0.980f, 1f, 1.040f, 1f, 1.080f, 1.15f)
    const val FOREARM_BACK = 1.1f
    const val FOREARM_FRONT = 0.9f
    val THIGH = floatArrayOf(0.550f, 0.7f, 0.700f, 1f, 0.780f, 1f, 0.860f, 1.25f)
    val LOWER_LEG = floatArrayOf(0.110f, 0.4f, 0.220f, 0.7f, 0.360f, 1f, 0.480f, 1f, 0.550f, 0.7f)

    /** The outer side of the thigh against its front, a man and a woman. */
    const val OUTER_THIGH_MAN = 0.81f
    const val OUTER_THIGH_WOMAN = 1.02f

    /** A place where the skin is tied down: its middle and reach, out, back, up, and what the layer is taken times in it. */
    class Spot(val arm: Boolean, val x: Float, val y: Float, val z: Float, val wide: Float, val deep: Float, val high: Float, val by: Float)

    /** Where the deltoid ends and the tibial tract low outside the thigh. */
    val TETHERS = listOf(Spot(true, 0.258f, 0.035f, 1.250f, 0.025f, 0.035f, 0.030f, 0.8f), Spot(false, 0.155f, 0.012f, 0.580f, 0.030f, 0.060f, 0.075f, 0.9f))

    /** The same on the trunk, where it only brings out more of the forms under it: the line down the belly and the furrow of the spine. */
    val TRUNK_TETHERS = listOf(Spot(false, 0f, -0.100f, 1.110f, 0.009f, 0.060f, 0.130f, 0.45f), Spot(false, 0f, 0.100f, 1.190f, 0.013f, 0.060f, 0.230f, 0.35f))

    /** The most fat over the point of the elbow and over the knee cap, metres: the knee's at 15 % body fat and what a percent adds to it. */
    const val ELBOW_CAP = 0.002f
    const val KNEE_CAP = 0.003f
    const val KNEE_CAP_PER_PERCENT = 0.00015f
    val ELBOW_POINT = Spot(true, 0.228f, 0.070f, 1.105f, 0.025f, 0.025f, 0.022f, 1f)
    val KNEE_POINT = Spot(false, 0.082f, -0.040f, 0.495f, 0.030f, 0.030f, 0.030f, 1f)

    /** How round an arm is at the elbow to how wide the bone is there, and what of the filling the point of the elbow goes without. */
    const val ELBOW_ROUND = 3.95f
    const val POINT = 0.7f

    /** Where along the upper arm from the elbow up its round is measured, as shares of its length, how far apart, and in how many turns. */
    const val FIRST = -0.15f
    const val SLICE = 0.05f
    const val SLICES = 15
    const val TURNS = 16

    /** How far a softened form reaches in vertices, and as far as it may go in. */
    const val SOFT = 24
    const val SUNK = 0.0006f

    /** Fat this thick has moved the skin of the trunk by itself, and the least a finer form of [FatForm] changes, metres of layer. Used in [BodySkinner]. */
    const val TAKEN = 0.014f
    const val FORM_LEAST = 0.004f

    /** How far a vertex stands out against those next to it from where on the net is combed. */
    const val ROUGH = 0.0007f

    /** How far, in vertices, the ripples of an arm are evened out. */
    const val RIPPLE = 4
}

/**
 * Lays the skin of the limbs on the muscles themselves, the thickness of skin and fat away from every belly. Between the bellies it is drawn taut, and fat fills
 * what is left of a furrow as far as it is thick there. Nowhere on the body does a muscle come nearer the outside than skin is thick.
 */
internal class OuterSeat(private val asset: SkinAsset, private val relief: OuterRelief, body: BodyAsset, under: IntArray, pit: FloatArray, fork: FloatArray) {
    private val n = asset.count
    private val links = asset.fine.links

    private val humeri = body.parts.filter { it.name.startsWith("humerus") }

    /** The arm with the shoulder over it, where definition goes soft under fat. */
    private val arms = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        ease((asset.armed[v] - 0.55f) / 0.35f) * ease((1.45f - z) / 0.08f) * ease((z - 0.86f) / 0.04f) * (1f - asset.solid[v])
    }

    /** Where the skin goes by the muscles: upper arm, thigh and lower leg. The elbow and forearm keep the finer relief they have. */
    val limbs = links.even(
        FloatArray(n) { v ->
            val x = abs(asset.rest[v * 3])
            val z = asset.rest[v * 3 + 2]
            val arm = ease((asset.armed[v] - 0.55f) / 0.35f) * ease((1.41f - z) / 0.07f) * ease((z - 1.105f) / 0.055f)
            val leg = if (asset.armed[v] > 0.5f) 0f else ease((0.87f - z) / 0.08f) * ease((z - 0.11f) / 0.06f) * ease((x - 0.012f - 0.6f * max(0f, z - 0.76f)) / 0.025f)
            max(arm, leg) * (1f - asset.solid[v]) * (1f - pit[v]) * (1f - fork[v])
        }, 1, 6, 0.6f
    )

    /** The lower leg, whose many thin muscles lie bound in a tight sheath that the skin does not follow into. */
    private val sheath = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.5f) 0f else ease((0.47f - z) / 0.08f)
    }

    private val open = FloatArray(n) { v -> if (asset.eye[v]) 0f else (1f - asset.solid[v]) * (1f - 0.5f * pit[v]) * (1f - fork[v]) }

    private class Seam(val x: Float, val y: Float, val z: Float, val much: Float, val kind: Furrow)

    private val upperArm = body.upperArm
    private val indices = body.indices
    private val posterior = listOf("_left", "_right").map { side -> body.parts.filter { it.name == "triceps_brachii$side" || it.name == "anconeus$side" || it.name == "humerus$side" } }

    /** The seams between two muscles or two heads of one under the skin of the limbs, and the kind of furrow each is. */
    private val lines: List<Seam> = run {
        val head = headsOf(body)
        val name = arrayOfNulls<String>(head.size)
        for (part in body.parts) name.fill(part.name.substringBeforeLast('_'), part.vertexStart, part.vertexStart + part.vertexCount)
        val over = IntArray(n) { if (under[it * 3] < 0) -1 else head[under[it * 3]] }
        val line = ArrayList<Seam>()
        for (v in 0 until n) {
            if (over[v] < 0 || limbs[v] <= 0f) continue
            for (e in links.start[v] until links.start[v + 1]) {
                val u = links.next[e]
                if (u < v || over[u] < 0 || over[u] == over[v]) continue
                val a = name[under[v * 3]]
                val b = name[under[u * 3]]
                val pair = setOf(a, b)
                val x = (asset.rest[v * 3] + asset.rest[u * 3]) / 2f
                // what lies between the muscles of the upper arm is filled, see [tauten]
                if (a in UPPER && b in UPPER) continue
                val kind = when {
                    a == "quadriceps" && b == "quadriceps" -> QUADRICEPS_HEADS
                    "quadriceps" in pair && "hamstrings" in pair -> ILIOTIBIAL
                    else -> PLAIN
                }
                line += Seam(x, (asset.rest[v * 3 + 1] + asset.rest[u * 3 + 1]) / 2f, (asset.rest[v * 3 + 2] + asset.rest[u * 3 + 2]) / 2f, 1f, kind)
            }
        }
        smoothed(line)
    }

    /** The form across a seam by the distance from it, and the width and depth of the furrow there. */
    private val seam = FloatArray(n)
    private val manWide = FloatArray(n) { PLAIN.man }
    private val womanWide = FloatArray(n) { PLAIN.woman }
    private val deeper = FloatArray(n) { PLAIN.depth }

    private fun key(x: Float, y: Float, z: Float, i: Int = 0, j: Int = 0, k: Int = 0): Int =
        (((floor(x / CELL).toInt() + i + 512) * 1024 + floor(y / CELL).toInt() + j + 512) * 1024) + floor(z / CELL).toInt() + k + 512

    private fun cells(points: List<Seam>): HashMap<Int, ArrayList<Seam>> =
        HashMap<Int, ArrayList<Seam>>().also { c -> for (p in points) c.getOrPut(key(p.x, p.y, p.z)) { ArrayList() } += p }

    private inline fun near(cells: HashMap<Int, ArrayList<Seam>>, x: Float, y: Float, z: Float, use: (Seam, Float) -> Unit) {
        for (i in -1..1) for (j in -1..1) for (k in -1..1) cells[key(x, y, z, i, j, k)]?.let { list ->
            for (p in list) use(p, (p.x - x) * (p.x - x) + (p.y - y) * (p.y - y) + (p.z - z) * (p.z - z))
        }
    }

    /** The seams as they run, without the steps of the net: every point goes to the middle of those round it. */
    private fun smoothed(line: List<Seam>): List<Seam> {
        val round = cells(line)
        return line.map { at ->
            var x = 0f
            var y = 0f
            var z = 0f
            var all = 0f
            near(round, at.x, at.y, at.z) { p, d ->
                val w = exp(-d / (STEP * STEP))
                x += w * p.x
                y += w * p.y
                z += w * p.z
                all += w
            }
            Seam(x / all, y / all, z / all, at.much, at.kind)
        }
    }

    init {
        val round = cells(lines)
        for (v in 0 until n) {
            if (limbs[v] <= 0f) continue
            var best = CELL * CELL
            var found: Seam? = null
            near(round, asset.rest[v * 3], asset.rest[v * 3 + 1], asset.rest[v * 3 + 2]) { p, d ->
                if (d < best) {
                    best = d
                    found = p
                }
            }
            val at = found ?: continue
            seam[v] = at.much * (exp(-best / (NARROW * NARROW)) - 0.3f * exp(-best / (6f * NARROW * NARROW)))
            manWide[v] = at.kind.man
            womanWide[v] = at.kind.woman
            deeper[v] = at.kind.depth
        }
        for (field in listOf(manWide, womanWide, deeper)) links.even(field, 1, 4, 0.6f).copyInto(field)
    }

    private fun between(by: FloatArray, z: Float): Float {
        if (z <= by[0]) return by[1]
        var i = 2
        while (i < by.size) {
            if (z <= by[i]) return by[i - 1] + (by[i + 1] - by[i - 1]) * (z - by[i - 2]) / (by[i] - by[i - 2])
            i += 2
        }
        return by[by.size - 1]
    }

    private fun within(spot: Spot, v: Int): Float {
        if (spot.arm != asset.armed[v] > 0.5f) return 0f
        val a = (abs(asset.rest[v * 3]) - spot.x) / spot.wide
        val b = (asset.rest[v * 3 + 1] - spot.y) / spot.deep
        val c = (asset.rest[v * 3 + 2] - spot.z) / spot.high
        return exp(-(a * a + b * b + c * c))
    }

    /** What the layer of a place of fat is taken times at every vertex of a limb, a man's and a woman's; the mean over the limbs is 1, and 1 anywhere else. */
    private val places: Array<FloatArray> = Array(2) { who ->
        val of = FloatArray(n) { v ->
            val x = abs(asset.rest[v * 3])
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            var by = if (asset.armed[v] > 0.5f) {
                val back = ease((y - 0.015f) / 0.04f)
                val upper = between(UPPER_ARM_BACK, z) * back + between(UPPER_ARM_FRONT, z) * (1f - back)
                val lower = between(FOREARM, z) * (FOREARM_BACK * back + FOREARM_FRONT * (1f - back))
                lower + (upper - lower) * ease((z - 1.08f) / 0.05f)
            } else {
                val leg = between(LOWER_LEG, z)
                val outer = ease((x - 0.125f) / 0.03f) * ease((z - 0.55f) / 0.05f) * ease((0.86f - z) / 0.05f)
                (leg + (between(THIGH, z) - leg) * ease((z - 0.50f) / 0.08f)) * (1f + (((if (who == 0) OUTER_THIGH_MAN else OUTER_THIGH_WOMAN)) - 1f) * outer)
            }
            for (s in TETHERS) by *= 1f + (s.by - 1f) * within(s, v)
            by
        }
        var sum = 0f
        var all = 0f
        for (v in 0 until n) {
            sum += of[v] * limbs[v]
            all += limbs[v]
        }
        FloatArray(n) { v ->
            val z = asset.rest[v * 3 + 2]
            // a limb and its joints, beyond the parts the muscles are laid on
            val on = if (asset.armed[v] > 0.5f) ease((1.41f - z) / 0.07f) else ease((0.87f - z) / 0.08f)
            1f + (of[v] * all / sum - 1f) * on * (1f - asset.solid[v])
        }
    }

    /** The front and outer side of the lower leg where muscle lies under the skin, not the flat of the shin bone. */
    private val shinMuscle: FloatArray = run {
        val bone = BooleanArray(body.positions.size / 3)
        for (part in body.parts) if (part.name.startsWith("tibia_")) bone.fill(true, part.vertexStart, part.vertexStart + part.vertexCount)
        links.even(
            FloatArray(n) { v ->
                val z = asset.rest[v * 3 + 2]
                if (asset.armed[v] > 0.5f || under[v * 3] < 0 || bone[under[v * 3]]) 0f else ease((0.45f - z) / 0.05f) * ease((z - 0.14f) / 0.06f) * (1f - asset.solid[v])
            }, 1, 8, 0.6f
        )
    }

    /** Skin and fat at every vertex as the skin is laid by it: what [layer] of fat has there, no more than [cover], and [cover] where the calf's fat goes round the leg. */
    fun thickness(cover: FloatArray, layer: FloatArray): FloatArray =
        FloatArray(n) { v -> min(cover[v], layer[v] + OuterRelief.SKIN) }

    /**
     * Makes of [cover], the skin and fat at every vertex by its places of fat, what it is at the point itself: thinner where the skin is tied down, and only as
     * thick over the point of the elbow and the knee cap as lies there.
     */
    fun place(cover: FloatArray, sex: Float, percent: Float, calf: Float) {
        val front = (calf - OuterRelief.SKIN) * (LEG_FRONT_MAN + (LEG_FRONT_WOMAN - LEG_FRONT_MAN) * sex)
        for (v in 0 until n) {
            var fat = (cover[v] - OuterRelief.SKIN) * (places[0][v] + (places[1][v] - places[0][v]) * sex)
            fat += max(0f, front - fat) * shinMuscle[v]
            for ((spot, most) in listOf(ELBOW_POINT to ELBOW_CAP, KNEE_POINT to max(ELBOW_CAP, KNEE_CAP + (percent - 15f) * KNEE_CAP_PER_PERCENT))) {
                val w = min(1f, 1.5f * within(spot, v))
                if (w > 0f) fat += (min(fat, most) - fat) * w
            }
            cover[v] = OuterRelief.SKIN + fat
        }
    }

    /** [off] as the forms of the trunk show through it: less where the skin is tied down there. */
    fun tethered(off: FloatArray): FloatArray = FloatArray(n) { v ->
        var by = 1f
        for (s in TRUNK_TETHERS) by *= 1f + (s.by - 1f) * within(s, v)
        OuterRelief.SKIN + (off[v] - OuterRelief.SKIN) * by
    }

    /** What of the arm [lay] does not draw: the forearm, the elbow and the shoulder. */
    private val rest = FloatArray(n) { arms[it] * (1f - limbs[it]) }

    /**
     * Moves [skin] along [up]. [off] is how thick skin and fat are at every vertex and [shown] 0 where cloth lies over the skin, which spans every furrow. Before the [last] time a single look
     * at the muscles does.
     */
    fun lay(skin: FloatArray, up: FloatArray, points: FloatArray, off: FloatArray, large: Float, woman: Boolean, shown: FloatArray, last: Boolean) {
        val hit = relief.height(skin, up, points, ABOVE, large, if (last) limbs else null)
        val crest = relief.filled(hit)
        var taut = crest
        repeat(PULLS) {
            val even = links.even(taut, 1, 1, 0.7f)
            taut = FloatArray(n) { max(crest[it], even[it]) }
        }
        val wide = if (woman) womanWide else manWide
        val seat = FloatArray(n) { v ->
            val left = shown[v] * (1f - SPANS - SHEATHED * sheath[v]) * shows(off[v], wide[v])
            val deep = (taut[v] - crest[v]) * DEPTH * deeper[v]
            taut[v] - DEEPEST * (1f - exp(-left * deep / DEEPEST)) + OuterRelief.SKIN + off[v] - OuterRelief.SKIN + FASCIA
        }
        val even = links.even(seat, 1, 1, 0.5f)
        val cut = FloatArray(n) { v -> GROOVE * seam[v] * deeper[v] * (1f - 0.75f * sheath[v]) * shows(off[v], wide[v]) * shown[v] }
        // the lie of the skin is evened out wider than the lines cut into it, which stay sharp
        val there = FloatArray(n) { v -> limbs[v] * (1f - OuterBody.ease((off[v] - LOOSE) / LOOSE)) }
        val lie = links.even(FloatArray(n) { v -> (if (hit[v].isNaN()) even[v] else max(even[v], hit[v] + OuterRelief.SKIN)) * there[v] }, 1, 3, 0.6f)
        val line = links.even(FloatArray(n) { cut[it] * there[it] }, 1, 1, 0.5f)
        val smooth = FloatArray(n) { lie[it] - line[it] }
        // what still comes through anywhere pushes the skin out, with a soft edge round it
        val short = FloatArray(n) { v -> if (hit[v].isNaN()) 0f else (hit[v] + OuterRelief.SKIN - HELD * max(0f, cut[v]) - smooth[v]).coerceIn(0f, MOST_OUT) * open[v] }
        val round = links.even(short, 1, 6, 0.6f)
        val push = links.even(FloatArray(n) { max(short[it], round[it]) }, 1, 3, 0.6f)
        for (v in 0 until n) {
            val by = smooth[v] + push[v]
            for (k in v * 3 until v * 3 + 3) skin[k] += up[k] * by
        }
    }

    /**
     * The muscles of the arm thin to tendons above the elbow, but the arm does not: from the width of the elbow on it is never less round than that, and grows
     * into the belly. The point of the elbow stays out.
     */
    fun bridge(skin: FloatArray, points: FloatArray) {
        for (bone in humeri) {
            var low = bone.vertexStart
            var high = bone.vertexStart
            for (i in bone.vertexStart until bone.vertexStart + bone.vertexCount) {
                if (points[i * 3 + 2] < points[low * 3 + 2]) low = i
                if (points[i * 3 + 2] > points[high * 3 + 2]) high = i
            }
            val axis = FloatArray(3) { points[high * 3 + it] - points[low * 3 + it] }
            val long = length(axis)
            for (k in 0..2) axis[k] /= long
            fun along(p: FloatArray, i: Int, from: FloatArray) = (0..2).sumOf { ((p[i * 3 + it] - from[it]) * axis[it]).toDouble() }.toFloat()
            val foot = FloatArray(3) { points[low * 3 + it] }
            val end = (bone.vertexStart until bone.vertexStart + bone.vertexCount).filter { along(points, it, foot) < 0.035f }
            val middle = FloatArray(3) { k -> end.sumOf { points[it * 3 + k].toDouble() }.toFloat() / end.size }
            // two directions across the bone, the second of them to the back
            val back = FloatArray(3) { (if (it == 1) 1f else 0f) - axis[1] * axis[it] }
            length(back).let { l -> for (k in 0..2) back[k] /= l }
            val side = floatArrayOf(axis[1] * back[2] - axis[2] * back[1], axis[2] * back[0] - axis[0] * back[2], axis[0] * back[1] - axis[1] * back[0])
            fun across(p: FloatArray, i: Int, d: FloatArray) = (0..2).sumOf { ((p[i * 3 + it] - middle[it] - axis[it] * along(p, i, middle)) * d[it]).toDouble() }.toFloat()
            var wide = 0f
            for (turn in 0 until 36) {
                val a = turn * PI.toFloat() / 36f
                val to = FloatArray(3) { back[it] * cos(a) + side[it] * kotlin.math.sin(a) }
                var least = 1f
                var most = -1f
                for (i in end) across(points, i, to).let { least = min(least, it); most = max(most, it) }
                wide = max(wide, most - least)
            }
            val near = (0 until n).filter { asset.armed[it] > 0.5f && skin[it * 3] * middle[0] > 0f && along(skin, it, middle) / long in -0.15f..0.55f }
            val angle = near.associateWith { atan2(across(skin, it, side), across(skin, it, back)) }
            val out = near.associateWith { v -> across(skin, v, back).let { b -> across(skin, v, side).let { s -> sqrt(b * b + s * s) } } }
            val round = FloatArray(SLICES) { slice ->
                val t = FIRST + slice * SLICE
                val far = FloatArray(TURNS)
                for (v in near) if (abs(along(skin, v, middle) / long - t) < SLICE / 2f && out.getValue(v) < 0.09f) {
                    val bin = ((angle.getValue(v) / (2f * PI.toFloat()) + 0.5f) * TURNS).toInt().coerceIn(0, TURNS - 1)
                    far[bin] = max(far[bin], out.getValue(v))
                }
                val full = (0 until TURNS).filter { far[it] > 0f }
                var sum = 0f
                for (k in full.indices) {
                    val a = full[k]
                    val b = full[(k + 1) % full.size]
                    val turn = ((b - a + TURNS) % TURNS) * 2f * PI.toFloat() / TURNS
                    sum += sqrt(max(0f, far[a] * far[a] + far[b] * far[b] - 2f * far[a] * far[b] * cos(turn)))
                }
                sum
            }
            val joint = wide * ELBOW_ROUND
            val belly = round[((0.45f - FIRST) / SLICE).roundToInt()]
            val short = FloatArray(SLICES) { slice ->
                val t = FIRST + slice * SLICE
                val least = joint + max(0f, belly - joint) * ease((t - 0.07f) / 0.38f)
                max(0f, least - round[slice]) / (2f * PI.toFloat()) * ease((t + 0.11f) / 0.09f) * ease((0.47f - t) / 0.12f)
            }
            repeat(2) {
                val was = short.copyOf()
                for (k in 1 until SLICES - 1) short[k] = 0.25f * was[k - 1] + 0.5f * was[k] + 0.25f * was[k + 1]
            }
            for (v in near) {
                val t = along(skin, v, middle) / long
                val at = ((t - FIRST) / SLICE).coerceIn(0f, SLICES - 1.001f)
                // a curve through the slices, that leaves no edge at them
                var by = short[at.toInt()] + (short[at.toInt() + 1] - short[at.toInt()]) * ease(at - at.toInt()) * 0.5f +
                    (short[at.toInt() + 1] - short[at.toInt()]) * (at - at.toInt()) * 0.5f
                val far = out.getValue(v)
                if (by <= 0f || far < 1e-4f) continue
                val behind = across(skin, v, back) / far
                by *= 1f - POINT * ease((behind - 0.75f) / 0.25f) * ease((0.07f - abs(t + 0.01f)) / 0.04f)
                by *= ease((asset.armed[v] - 0.55f) / 0.35f) * (1f - asset.solid[v])
                val from = FloatArray(3) { skin[v * 3 + it] - middle[it] - axis[it] * along(skin, v, middle) }
                for (k in 0..2) skin[v * 3 + k] += from[k] / far * by
            }
        }
    }

    /**
     * Evens out what the arm shows by how thick skin and fat, [off], are on the whole of it. Forearm, elbow and shoulder lose what a furrow of [ARM_WIDTH] would;
     * the upper arm, whose furrows [lay] has drawn by that, only fades out between [FADE_FROM] and [NONE_AT]. Fat fills the furrows and does not take from the
     * bellies. The lower leg fills by the fat at each point.
     */
    fun soften(skin: FloatArray, up: FloatArray, off: FloatArray, woman: Boolean) {
        var sum = 0f
        var all = 0f
        for (v in 0 until n) {
            sum += off[v] * arms[v]
            all += arms[v]
        }
        val thick = sum / all
        val fade = FADE_MOST * ease((thick / (if (woman) WOMAN_NARROW else 1f) - FADE_FROM) / (NONE_AT - FADE_FROM))
        val lost = max(fade, 1f - shows(thick, ARM_WIDTH))
        val much = FloatArray(n) { fade * arms[it] + (lost - fade) * rest[it] + shank[it] * (1f - shows(off[it], PLAIN.man)) }
        val even = links.even(skin, 3, SOFT, 0.6f)
        val fine = links.even(FloatArray(n * 3) { skin[it] - even[it] }, 3, SOFT, 0.6f)
        val move = FloatArray(n * 3) { (even[it] + fine[it] - skin[it]) * much[it / 3] }
        val sunk = FloatArray(n) { v -> max(0f, -(0..2).sumOf { (move[v * 3 + it] * up[v * 3 + it]).toDouble() }.toFloat() - SUNK) }
        val round = links.even(sunk, 1, 4, 0.6f)
        for (v in 0 until n) max(sunk[v], round[v]).let { back -> for (k in v * 3 until v * 3 + 3) skin[k] += move[k] + up[k] * back }
    }

    /**
     * Keeps the skin everywhere as far off the muscle as skin and most of the site's own fat, [cover], are thick: pushed out where it is nearer, with a soft edge.
     * The muscle was found [hit] metres along [way] from the skin as it lay at [from]. Head, hands and feet are left, and what the bra and bust cover.
     */
    fun floor(skin: FloatArray, from: FloatArray, way: FloatArray, hit: FloatArray, cover: FloatArray, woman: Boolean) {
        val short = FloatArray(n) { v ->
            if (hit[v].isNaN() || floored[v] <= 0f) 0f else {
                var clear = -hit[v]
                for (k in v * 3 until v * 3 + 3) clear += (skin[k] - from[k]) * way[k]
                val share = FLOOR + (FLOOR_TRUNK - FLOOR) * max(shinMuscle[v], if (woman) womanThinTrunk[v] else manThinTrunk[v])
                val least = OuterRelief.SKIN + (cover[v] - OuterRelief.SKIN) * share
                (least - clear).coerceIn(0f, FLOOR_MOST) * floored[v] * if (woman) womanFloored[v] else 1f
            }
        }
        // what is short only along a furrow stays a furrow: first off all round each place, then back out as far as was short beside it
        var wide = short
        repeat(2) {
            val even = links.even(wide, 1, 4, 0.6f)
            wide = FloatArray(n) { min(wide[it], even[it]) }
        }
        repeat(2) {
            val even = links.even(wide, 1, 4, 0.6f)
            wide = FloatArray(n) { max(wide[it], even[it]) }
        }
        val push = links.even(wide, 1, 4, 0.6f)
        for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += way[k] * push[v] * open[v]
    }

    private val floored = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        val body = if (asset.armed[v] > 0.5f) ease((z - 0.86f) / 0.05f) else ease((1.45f - z) / 0.05f) * ease((z - 0.10f) / 0.05f)
        body * (1f - asset.solid[v]) * (1f - fork[v])
    }

    private val womanThinTrunk = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.5f) 0f else ease((z - 1.17f) / 0.05f) * ease((1.45f - z) / 0.05f) * ease((asset.rest[v * 3 + 1] - 0.01f) / 0.03f)
    }

    private val manThinTrunk = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.5f) 0f else ease((z - 1.17f) / 0.05f) * ease((1.45f - z) / 0.05f)
    }

    private val womanFloored = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        val chest = if (asset.armed[v] > 0.5f) 0f else ease((z - 1.08f) / 0.04f) * ease((1.45f - z) / 0.04f) * ease((0.06f - asset.rest[v * 3 + 1]) / 0.03f)
        ease((-0.002f - asset.bra[v]) / 0.012f) * (1f - chest)
    }

    /** The lower leg, where the furrows fill vertex by vertex. */
    private val shank = FloatArray(n) { v ->
        val z = asset.rest[v * 3 + 2]
        if (asset.armed[v] > 0.5f) 0f else ease((0.48f - z) / 0.06f) * ease((z - 0.12f) / 0.06f) * (1f - asset.solid[v])
    }

    private fun length(a: FloatArray) = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])

    /** Takes out the teeth that a fold running across the net leaves: only where the surface goes out and in from one vertex to the next. */
    fun comb(skin: FloatArray, up: FloatArray) {
        val middle = links.even(skin, 3, 1, 1f)
        val bend = FloatArray(n) { v -> (0..2).sumOf { (up[v * 3 + it] * (middle[v * 3 + it] - skin[v * 3 + it])).toDouble() }.toFloat() }
        val round = links.even(bend, 1, 1, 0.8f)
        val rough = links.even(FloatArray(n) { abs(bend[it] - round[it]) }, 1, 2, 0.6f)
        // the many fine lines of the forearm and elbow are no teeth
        val much = links.even(FloatArray(n) { open[it] * ease((rough[it] - ROUGH) / ROUGH) * if (asset.armed[it] > 0.5f) ease((asset.rest[it * 3 + 2] - 1.12f) / 0.04f) else 1f }, 1, 2, 0.6f)
        val even = links.even(skin, 3, 3, 0.6f)
        for (v in 0 until n) if (much[v] > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * min(1f, 1.5f * much[v])
        // the ripples of a lean arm, finer than its furrows: what is evened out comes back where it is broad
        val wide = links.even(skin, 3, RIPPLE, 0.6f)
        val back = links.even(FloatArray(n * 3) { skin[it] - wide[it] }, 3, RIPPLE, 0.6f)
        for (v in 0 until n) if (arms[v] > 0f) (arms[v] * (1f - ease(2.5f * abs(seam[v])))).let { w -> for (k in v * 3 until v * 3 + 3) skin[k] += (wide[k] + back[k] - skin[k]) * w }
    }

    /**
     * The sheath of the upper arm spans what lies between its muscles, where vessels, nerves and loose tissue fill the space: all round, the skin goes no deeper
     * under a tape laid taut about the arm than a furrow of that place shows through [off] metres of skin and fat.
     */
    fun tauten(skin: FloatArray, points: FloatArray, off: FloatArray, forms: MuscleFormShape, woman: Boolean) {
        val at = FloatArray(3)
        val push = FloatArray(n)
        val on = FloatArray(n)
        val way = FloatArray(n * 3)
        val sines = FloatArray(ROUND) { sin(2f * PI.toFloat() * it / ROUND) }
        val cosines = FloatArray(ROUND) { cos(2f * PI.toFloat() * it / ROUND) }
        for (side in 0..1) {
            val axis = upperArm.axis(points, side)
            val sign = if (side == 0) 1f else -1f
            val mine = (0 until n).filter { asset.armed[it] > 0.5f && asset.rest[it * 3] * sign > 0f }.toIntArray()
            val s = FloatArray(mine.size)
            val angle = FloatArray(mine.size)
            val radius = FloatArray(mine.size)
            val far = FloatArray(ROWS * ROUND)
            for ((i, v) in mine.withIndex()) {
                axis.of(skin[v * 3], skin[v * 3 + 1], skin[v * 3 + 2], at)
                s[i] = at[0]
                angle[i] = at[1]
                radius[i] = at[2]
                val h = (at[0] - FIRST_ROW) / ROW
                val c = (at[1] / (2f * PI.toFloat()) + 1f) * ROUND
                if (h < 0f || h >= ROWS - 1 || at[2] > 0.11f) continue
                for (row in h.toInt()..h.toInt() + 1) for (turn in c.toInt()..c.toInt() + 1) {
                    val o = row * ROUND + turn % ROUND
                    far[o] = max(far[o], at[2])
                }
            }
            // the taut line round every row
            val taut = FloatArray(ROWS * ROUND)
            val reach = FloatArray(ROUND)
            for (row in 0 until ROWS) {
                for (d in 0 until ROUND) {
                    var most = 0f
                    for (c in 0 until ROUND) most = max(most, far[row * ROUND + c] * (cosines[c] * cosines[d] + sines[c] * sines[d]))
                    reach[d] = most
                }
                for (c in 0 until ROUND) {
                    var least = 0.2f
                    for (d in 0 until ROUND) {
                        val along = cosines[c] * cosines[d] + sines[c] * sines[d]
                        if (along > 0.5f) least = min(least, reach[d] / along)
                    }
                    taut[row * ROUND + c] = least
                }
            }
            repeat(2) {
                val was = taut.copyOf()
                for (row in 1 until ROWS - 1) for (c in 0 until ROUND) (row * ROUND + c).let { o -> taut[o] = 0.25f * was[o - ROUND] + 0.5f * was[o] + 0.25f * was[o + ROUND] }
            }
            val split = max(0f, forms.value(MuscleForm.TRICEPS_SPLIT, side == 0))
            val parted = max(0f, forms.value(MuscleForm.BICEPS_SPLIT, side == 0))
            for ((i, v) in mine.withIndex()) {
                val here = s[i]
                val weight = ease((here - 0.20f) / 0.16f) * ease((1.20f - here) / 0.16f) * ease((0.11f - radius[i]) / 0.02f) * (1f - asset.solid[v])
                if (weight <= 0f) continue
                on[v] = weight
                val h = ((here - FIRST_ROW) / ROW).coerceIn(0f, ROWS - 1.001f)
                val c = (angle[i] / (2f * PI.toFloat()) + 1f) * ROUND
                val row = h.toInt()
                val turn = c.toInt()
                fun across(row: Int) = taut[row * ROUND + turn % ROUND] + (taut[row * ROUND + (turn + 1) % ROUND] - taut[row * ROUND + turn % ROUND]) * (c - turn)
                val short = across(row) + (across(row + 1) - across(row)) * (h - row) - radius[i]
                if (short <= 0f) continue
                val degrees = angle[i] * 180f / PI.toFloat()
                fun near(middle: Float, wide: Float): Float {
                    var d = abs(degrees - middle)
                    if (d > 180f) d = 360f - d
                    return exp(-(d / wide) * (d / wide))
                }
                // metres: the groove beside the biceps outside and inside, between its heads, the tendon of the triceps and the line between its heads
                var deep = 0.0010f
                deep += 0.0030f * near(108f, 25f) + 0.0016f * near(-105f, 25f)
                deep -= 0.0008f * near(175f, 25f)
                deep += 0.0030f * parted * near(175f, 18f)
                deep += 0.0035f * near(6f, 30f) * ease((here - 0.52f) / 0.12f) * ease((0.98f - here) / 0.1f)
                deep += (0.0008f + 0.0035f * split) * near(6f, 18f) * ease((0.66f - here) / 0.12f)
                // the hollow before the elbow and beside its point
                deep += 0.0030f * (near(180f, 40f) + near(50f, 20f)) * ease((here - 0.86f) / 0.1f)
                deep *= shows(off[v], ARM_WIDTH)
                val left = if (deep > 1e-5f) deep * (1f - exp(-short / deep)) else 0f
                push[v] = (short - left) * weight
                val a = sin(angle[i])
                val b = cos(angle[i])
                for (k in 0..2) way[v * 3 + k] = axis.out[k] * a + axis.back[k] * b
            }
        }
        val soft = links.even(push, 1, 2, 0.6f)
        for (v in 0 until n) if (way[v * 3] != 0f || way[v * 3 + 1] != 0f) for (k in v * 3 until v * 3 + 3) skin[k] += way[k] * soft[v]
        // the sheath lies smooth: what is finer than a belly is evened out
        val even = links.even(skin, 3, RIPPLE, 0.6f)
        val broad = links.even(FloatArray(n * 3) { skin[it] - even[it] }, 3, RIPPLE, 0.6f)
        val much = links.even(on, 1, 2, 0.6f)
        for (v in 0 until n) if (much[v] > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] + broad[k] - skin[k]) * much[v]
        horseshoe(skin, points, off, on)
        // the fat of the armpit rounds off where the muscles of chest, back and arm cross
        val round = links.even(skin, 3, ARMPIT, 0.6f)
        for (v in 0 until n) if (armpits[v] > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (round[k] - skin[k]) * armpits[v]
        frontFold(skin, points)
        calmEdges(skin)
        elbowAndWrist(skin, points, off, woman)
        heavyLegs(skin, points, off, woman)
    }

    /** The vertices of the outer end of the chest muscle of each side, where it goes into the front wall of the armpit. */
    private val foldEnds = listOf("_left", "_right").map { side ->
        body.parts.filter { it.name == "pectoralis_major_lower$side" || it.name == "pectoralis_major_mid$side" }
            .flatMap { p -> (p.vertexStart until p.vertexStart + p.vertexCount).filter { abs(body.positions[it * 3]) in FOLD_FROM..FOLD_TO && body.positions[it * 3 + 2] < FOLD_UP } }.toIntArray()
    }

    /**
     * The front wall of the armpit is one thick round fold in life. The muscles that make it, those of the chest and the front of the arm, end apart from each
     * other on the model: what lies hollow between their ends, seen from in front, is filled.
     */
    private fun frontFold(skin: FloatArray, points: FloatArray) {
        val weight = FloatArray(n)
        for (end in foldEnds) {
            if (end.isEmpty()) continue
            val at = FloatArray(3) { k -> end.sumOf { points[it * 3 + k].toDouble() }.toFloat() / end.size }
            for (v in 0 until n) {
                val x = skin[v * 3] - at[0]
                val y = skin[v * 3 + 1] - at[1]
                val z = skin[v * 3 + 2] - at[2]
                val d = (x * x + y * y + z * z) / (FOLD_WIDE * FOLD_WIDE)
                if (d < 4f) weight[v] = max(weight[v], exp(-d * d))
            }
        }
        repeat(FOLD_FILLS) {
            val even = links.even(skin, 3, FILL, 0.6f)
            for (v in 0 until n) {
                // only what moves forwards: the walls of the fold stay, the hollows between them come up
                if (weight[v] <= 0f || even[v * 3 + 1] >= skin[v * 3 + 1]) continue
                for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * weight[v]
            }
        }
    }

    /** How much of the fine creases at every vertex is taken out: behind the knee, along the edge of the back muscle on the flank, behind the armpit and on the forearm. */
    private val creased = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val y = asset.rest[v * 3 + 1]
        val z = asset.rest[v * 3 + 2]
        val arm = asset.armed[v] > 0.5f
        fun within(at: Float, from: Float, to: Float, soft: Float) = ease((at - from) / soft + 0.5f) * ease((to - at) / soft + 0.5f)
        if (arm) max(0.55f * within(z, 0.87f, 1.10f, 0.05f), exp(-((x - 0.175f) * (x - 0.175f) + (y - 0.065f) * (y - 0.065f) + (z - 1.305f) * (z - 1.305f)) / (0.045f * 0.045f)))
        else maxOf(
            0.85f * within(z, 0.39f, 0.57f, 0.05f) * within(y, 0.025f, 0.2f, 0.03f),
            0.7f * within(z, 1.03f, 1.25f, 0.05f) * within(x, 0.105f, 0.185f, 0.03f) * within(y, -0.035f, 0.085f, 0.03f),
            exp(-((x - 0.160f) * (x - 0.160f) + (y - 0.075f) * (y - 0.075f) + (z - 1.300f) * (z - 1.300f)) / (0.045f * 0.045f))
        )
    }

    private fun calmEdges(skin: FloatArray) {
        val even = links.even(skin, 3, CALM_PASSES, 0.6f)
        for (v in 0 until n) if (creased[v] > 0.01f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * creased[v]
    }

    private val forearmBones = listOf("_left", "_right").map { side -> listOf("ulna", "radius").mapNotNull { stem -> body.parts.firstOrNull { it.name == stem + side } } }

    /** The point of the elbow stands out with a hollow on its outer side while little covers it, and the wrist is as broad as that of a person. */
    private fun elbowAndWrist(skin: FloatArray, points: FloatArray, off: FloatArray, woman: Boolean) {
        for ((side, two) in forearmBones.withIndex()) {
            if (two.size != 2) continue
            val sign = if (side == 0) 1f else -1f
            val (ulna, radius) = two
            fun all(p: BodyPart) = p.vertexStart until p.vertexStart + p.vertexCount
            fun mean(list: List<Int>) = FloatArray(3) { k -> list.sumOf { points[it * 3 + k].toDouble() }.toFloat() / list.size }
            val top = all(ulna).maxOf { points[it * 3 + 2] }
            val point = mean(all(ulna).filter { points[it * 3 + 2] > top - 0.012f })
            val foot = (all(ulna) + all(radius)).minOf { points[it * 3 + 2] }
            val wrist = mean((all(ulna) + all(radius)).filter { points[it * 3 + 2] < foot + 0.025f })
            val wider = if (woman) 0.0010f else 0.0024f
            for (v in 0 until n) {
                if (asset.armed[v] < 0.5f || asset.rest[v * 3] * sign <= 0f) continue
                val x = skin[v * 3]
                val y = skin[v * 3 + 1]
                val z = skin[v * 3 + 2]
                val dz = z - wrist[2] - 0.015f
                if (abs(dz) < 0.08f) {
                    val wx = x - wrist[0]
                    val wy = y - wrist[1]
                    val long = sqrt(wx * wx + wy * wy)
                    if (long > 1e-4f && long < 0.06f) {
                        val push = wider * exp(-(dz / 0.035f) * (dz / 0.035f))
                        skin[v * 3] += wx / long * push
                        skin[v * 3 + 1] += wy / long * push
                    }
                }
                // the back of the elbow, where the skin is nearest the bone
                val bare = 1f - ease((off[v] - 0.003f) / 0.007f)
                if (bare <= 0f || y < point[1]) continue
                fun near(ox: Float, oz: Float, wide: Float, high: Float): Float {
                    val a = (x - point[0] - ox) / wide
                    val b = (z - point[2] - oz) / high
                    return exp(-(a * a + b * b))
                }
                skin[v * 3 + 1] += bare * (0.0045f * near(0f, -0.005f, 0.016f, 0.020f) - 0.0035f * near(sign * 0.024f, 0.004f, 0.012f, 0.016f))
            }
        }
    }

    private val legBones = listOf("_left", "_right").map { side -> listOf("femur", "tibia").map { stem -> body.parts.first { it.name == stem + side } } }

    /** The vertices of the skin of each leg above the foot. */
    private val legs = listOf(1f, -1f).map { sign -> (0 until n).filter { asset.armed[it] < 0.5f && asset.rest[it * 3] * sign > 0f && asset.rest[it * 3 + 2] in 0.06f..0.86f }.toIntArray() }

    /**
     * Fat does not lie on a leg as an even coat. As it gathers it spans the hollows between the muscles, beside the shin and beside the heel cord, and the waist
     * below the knee, until the leg runs in one soft cone from the thigh over the knee to the calf, the knee a shallow plate in it. A woman gathers a little more
     * high outside the thigh. The malleoli and the foot keep their own cover.
     */
    private fun heavyLegs(skin: FloatArray, points: FloatArray, off: FloatArray, woman: Boolean) {
        // how much fat the thighs carry, from their typical cover
        val cover = legs.flatMap { leg -> leg.filter { asset.rest[it * 3 + 2] in 0.55f..0.75f }.map { off[it] } }.sorted()
        if (cover.isEmpty()) return
        val heavy = ease((cover[cover.size / 2] - if (woman) 0.015f else 0.010f) / 0.012f)
        if (heavy <= 0f) return
        for ((side, leg) in legs.withIndex()) {
            val sign = if (side == 0) 1f else -1f
            val (femur, tibia) = legBones[side]
            fun end(part: BodyPart, top: Boolean): FloatArray {
                val all = part.vertexStart until part.vertexStart + part.vertexCount
                val edge = if (top) all.maxOf { points[it * 3 + 2] } else all.minOf { points[it * 3 + 2] }
                val near = all.filter { abs(points[it * 3 + 2] - edge) < 0.035f }
                return FloatArray(3) { k -> near.sumOf { points[it * 3 + k].toDouble() }.toFloat() / near.size }
            }
            val hip = end(femur, true)
            val knee = end(femur, false)
            val ankle = end(tibia, false)
            // straight out from the bone, level
            val way = FloatArray(leg.size * 2)
            val radius = FloatArray(leg.size)
            val turn = FloatArray(leg.size)
            val row = FloatArray(leg.size)
            val low = ankle[2] + 0.015f
            val rows = ((knee[2] + LEG_UP - low) / LEG_ROW).toInt() + 2
            val far = FloatArray(rows * ROUND)
            for ((i, v) in leg.withIndex()) {
                val z = skin[v * 3 + 2]
                val from = if (z > knee[2]) knee else ankle
                val to = if (z > knee[2]) hip else knee
                val along = ((z - from[2]) / (to[2] - from[2])).coerceIn(0f, 1f)
                val x = skin[v * 3] - from[0] - (to[0] - from[0]) * along
                val y = skin[v * 3 + 1] - from[1] - (to[1] - from[1]) * along
                val long = sqrt(x * x + y * y).coerceAtLeast(1e-6f)
                way[i * 2] = x / long
                way[i * 2 + 1] = y / long
                radius[i] = long
                turn[i] = (atan2(y, x) / (2f * PI.toFloat()) + 1f) * ROUND
                row[i] = (z - low) / LEG_ROW
                if (row[i] < 0f || row[i] >= rows - 1 || long > 0.2f) continue
                for (h in row[i].toInt()..row[i].toInt() + 1) for (c in turn[i].toInt()..turn[i].toInt() + 1) {
                    val o = h * ROUND + c % ROUND
                    far[o] = max(far[o], long)
                }
            }
            // the line the fat lies under: taut round every height, and from the calf to the thigh without a waist below the knee
            val cosines = FloatArray(ROUND) { cos(2f * PI.toFloat() * it / ROUND) }
            val full = FloatArray(rows * ROUND)
            for (h in 0 until rows) {
                val reach = FloatArray(ROUND) { d ->
                    var most = 0f
                    for (c in 0 until ROUND) most = max(most, far[h * ROUND + c] * cosines[abs(c - d)])
                    most
                }
                for (c in 0 until ROUND) {
                    var least = 0.25f
                    for (d in 0 until ROUND) if (cosines[abs(c - d)] > 0.5f) least = min(least, reach[d] / cosines[abs(c - d)])
                    full[h * ROUND + c] = least
                }
            }
            // how round the leg is at the calf and on the thigh, which the tapes have set and which filling in between must not add to
            fun girth(h: Int) = (0 until ROUND).sumOf { full[h * ROUND + it].toDouble() }.toFloat() / ROUND
            val top = ((knee[2] + THIGH_AT - low) / LEG_ROW).toInt().coerceIn(1, rows - 2)
            val calf = (1 until ((knee[2] - 0.05f - low) / LEG_ROW).toInt().coerceIn(2, rows - 1)).maxBy { girth(it) }
            val asCalf = girth(calf)
            val asThigh = girth(top)
            for (c in 0 until ROUND) {
                val peaks = ArrayList<Int>()
                for (h in 0 until rows) {
                    while (peaks.size > 1) {
                        val p = peaks[peaks.size - 2]
                        val q = peaks[peaks.size - 1]
                        if ((full[q * ROUND + c] - full[p * ROUND + c]) * (h - p) <= (full[h * ROUND + c] - full[p * ROUND + c]) * (q - p)) peaks.removeAt(peaks.size - 1) else break
                    }
                    peaks += h
                }
                for (k in 1 until peaks.size) {
                    val p = peaks[k - 1]
                    val q = peaks[k]
                    for (h in p + 1 until q) full[h * ROUND + c] = full[p * ROUND + c] + (full[q * ROUND + c] - full[p * ROUND + c]) * (h - p) / (q - p)
                }
            }
            repeat(3) {
                val was = full.copyOf()
                for (h in 1 until rows - 1) for (c in 0 until ROUND) {
                    val o = h * ROUND + c
                    full[o] = 0.25f * (was[o - ROUND] + was[o + ROUND]) + 0.2f * (was[h * ROUND + (c + 1) % ROUND] + was[h * ROUND + (c + ROUND - 1) % ROUND]) + 0.1f * was[o]
                }
            }
            val atCalf = max(0.935f, asCalf / girth(calf))
            val atThigh = asThigh / girth(top)
            val push = FloatArray(n)
            for ((i, v) in leg.withIndex()) {
                val z = skin[v * 3 + 2]
                val w = heavy * SMOOTHED * ease((z - low - 0.02f) / 0.07f) * ease((knee[2] + LEG_UP - z) / 0.08f)
                if (w <= 0f || row[i] < 0f || row[i] >= rows - 1) continue
                val h = row[i].toInt()
                val c = turn[i].toInt()
                fun across(h: Int) = full[h * ROUND + c % ROUND] + (full[h * ROUND + (c + 1) % ROUND] - full[h * ROUND + c % ROUND]) * (turn[i] - c)
                push[v] = max(0f, across(h) + (across(h + 1) - across(h)) * (row[i] - h) - radius[i]) * w
            }
            val soft = links.even(push, 1, 3, 0.6f)
            for ((i, v) in leg.withIndex()) {
                // drawn in again about the bone by what the filling added at those two tapes
                val z = skin[v * 3 + 2]
                val by = atCalf + (atThigh - atCalf) * ((row[i] - calf) / (top - calf)).coerceIn(0f, 1f)
                val w = ease((z - low - 0.02f) / 0.07f) * ease((knee[2] + LEG_UP + 0.10f - z) / 0.10f)
                val to = (radius[i] + soft[v]) * (1f + (by - 1f) * w) - radius[i]
                skin[v * 3] += way[i * 2] * to
                skin[v * 3 + 1] += way[i * 2 + 1] * to
            }
            val thigh = hip[2] - knee[2]
            for ((i, v) in leg.withIndex()) {
                val x = skin[v * 3]
                val y = skin[v * 3 + 1]
                val z = skin[v * 3 + 2]
                val outward = max(0f, sign * way[i * 2])
                fun bell(d: Float) = exp(-d * d)
                val pad0 = if (woman) 0.006f * bell((z - knee[2] - 0.78f * thigh) / 0.085f) * outward * outward else 0f
                var pad = pad0
                pad *= heavy
                skin[v * 3] = x + way[i * 2] * pad
                skin[v * 3 + 1] = y + way[i * 2 + 1] * pad
                // thighs that meet press on each other and do not pass through
                if (sign * skin[v * 3] < 0.001f) skin[v * 3] = sign * 0.001f
            }
        }
    }

    /** Where the folds of the armpit begin, in front and behind, on the resting skin. */
    private val armpits = FloatArray(n) { v ->
        val x = abs(asset.rest[v * 3])
        val y = asset.rest[v * 3 + 1]
        val z = asset.rest[v * 3 + 2]
        var most = 0f
        for (spot in ARMPITS) {
            val d = ((x - spot.x) * (x - spot.x) + (y - spot.y) * (y - spot.y) + (z - spot.z) * (z - spot.z)) / (spot.wide * spot.wide)
            most = max(most, exp(-d * d))
        }
        most
    }

    /**
     * On a lean arm the skin of the back of the upper arm goes by the triceps itself and not by the taut line over it: the two heads stand out, their lower
     * borders show over the flat tendon and the medial head beside it. Gone under [PLATE_GONE] metres of skin and fat.
     */
    private fun horseshoe(skin: FloatArray, points: FloatArray, off: FloatArray, on: FloatArray) {
        val at = FloatArray(3)
        val move = FloatArray(n)
        val way = FloatArray(n * 3)
        for (side in 0..1) {
            val axis = upperArm.axis(points, side)
            val muscle = back(points, axis, side)
            val sign = if (side == 0) 1f else -1f
            for (v in 0 until n) {
                if (on[v] <= 0f || asset.rest[v * 3] * sign <= 0f) continue
                val much = shows(off[v], PLATE_WIDTH) * (1f - ease((off[v] - PLATE_GONE + 0.004f) / 0.004f))
                if (much <= 0f) continue
                axis.of(skin[v * 3], skin[v * 3 + 1], skin[v * 3 + 2], at)
                val s = at[0]
                // degrees from the middle of the tendon, towards the outside
                val d = at[1] * 180f / PI.toFloat() - 6f
                val w = ease((110f - abs(d)) / 35f) * ease((s - 0.28f) / 0.14f) * ease((0.99f - s) / 0.09f)
                if (w <= 0f) continue
                val h = ((s - BACK_FIRST) / BACK_ROW).coerceIn(0f, BACK_ROWS - 1.001f)
                val c = ((at[1] + PI.toFloat()) / (2f * PI.toFloat()) * BACK_ROUND).coerceIn(0f, BACK_ROUND - 0.001f)
                val row = h.toInt()
                val turn = c.toInt()
                val next = (turn + 1) % BACK_ROUND
                fun across(row: Int) = muscle[row * BACK_ROUND + turn] + (muscle[row * BACK_ROUND + next] - muscle[row * BACK_ROUND + turn]) * (c - turn)
                val under = across(row) + (across(row + 1) - across(row)) * (h - row)
                if (under <= 0f) continue
                // as far as the arm is thick against that of most
                val large = max(1f, at[2] / 0.047f)
                val to = under + off[v] + FASCIA
                move[v] = (to - at[2]).coerceIn(-0.016f * large, 0.005f * large) * PLATE_SHOWS * w * much * on[v]
                val a = sin(at[1])
                val b = cos(at[1])
                for (k in 0..2) way[v * 3 + k] = axis.out[k] * a + axis.back[k] * b
            }
        }
        val soft = links.even(move, 1, 2, 0.6f)
        for (v in 0 until n) for (k in v * 3 until v * 3 + 3) skin[k] += way[k] * soft[v]
    }

    /** How far the triceps and the bone under it reach from the middle of the arm, on a grid along and round it. */
    private fun back(points: FloatArray, axis: BodyUpperArm.Axis, side: Int): FloatArray {
        val out = FloatArray(BACK_ROWS * BACK_ROUND)
        val at = FloatArray(3)
        for (part in posterior[side]) for (t in part.triStart until part.triStart + part.triCount) {
            val i = indices[t * 3] * 3
            val j = indices[t * 3 + 1] * 3
            val k = indices[t * 3 + 2] * 3
            for (f in 0..5) for (g in 0..5 - f) {
                val x = f / 5f
                val y = g / 5f
                val z = 1f - x - y
                axis.of(points[i] * x + points[j] * y + points[k] * z, points[i + 1] * x + points[j + 1] * y + points[k + 1] * z, points[i + 2] * x + points[j + 2] * y + points[k + 2] * z, at)
                val row = ((at[0] - BACK_FIRST) / BACK_ROW + 0.5f).toInt()
                if (row < 0 || row >= BACK_ROWS) continue
                val o = row * BACK_ROUND + (((at[1] + PI.toFloat()) / (2f * PI.toFloat()) * BACK_ROUND + 0.5f).toInt() % BACK_ROUND)
                out[o] = max(out[o], at[2])
            }
        }
        // what no sample fell on takes the mean round it, then the steps of the grid are taken out
        repeat(3) { pass ->
            val was = out.copyOf()
            for (row in 0 until BACK_ROWS) for (turn in 0 until BACK_ROUND) {
                val o = row * BACK_ROUND + turn
                var sum = 0f
                var count = 0
                for (r in max(0, row - 1)..min(BACK_ROWS - 1, row + 1)) for (c in -1..1) {
                    val x = was[r * BACK_ROUND + (turn + c + BACK_ROUND) % BACK_ROUND]
                    if (x > 0f) {
                        sum += x
                        count++
                    }
                }
                if (count > 0 && (was[o] <= 0f || pass == 2)) out[o] = sum / count
            }
        }
        return out
    }

    private fun ease(t: Float): Float = OuterBody.ease(t)

    private companion object {
        val UPPER = listOf("biceps_brachii", "brachialis", "triceps_brachii", "coracobrachialis")

        /** The grid the arm is looked at in by [tauten]: rows along it, from where and how far apart in shares of the humerus, and places round it. */
        const val ROWS = 38
        const val FIRST_ROW = 0.1f
        const val ROW = 0.033f
        const val ROUND = 48

        /** How much of the way from the taut line to the muscle the skin of a lean arm goes. */
        const val PLATE_SHOWS = 0.65f

        /** The grid of [back]. */
        const val BACK_ROWS = 46
        const val BACK_ROUND = 60
        const val BACK_FIRST = 0.18f
        const val BACK_ROW = 0.02f
        const val PLATE_WIDTH = 0.026f
        const val PLATE_GONE = 0.0095f

        /** The places of [armpits] and how often the skin is evened out there. */
        val ARMPITS = listOf(Spot(true, 0.207f, -0.022f, 1.338f, 0.032f, 0f, 0f, 1f), Spot(true, 0.194f, 0.100f, 1.342f, 0.034f, 0f, 0f, 1f), Spot(true, 0.167f, 0.103f, 1.350f, 0.030f, 0f, 0f, 1f),
            Spot(true, 0.171f, 0.018f, 1.285f, 0.028f, 0f, 0f, 1f), Spot(true, 0.168f, 0.070f, 1.308f, 0.022f, 0f, 0f, 1f))
        const val ARMPIT = 24
        const val CALM_PASSES = 12
        const val FOLD_FROM = 0.145f
        const val FOLD_TO = 0.200f
        const val FOLD_UP = 1.36f
        const val FOLD_WIDE = 0.050f
        const val FOLD_FILLS = 8
        const val SMOOTHED = 0.85f
        const val LEG_UP = 0.24f
        const val LEG_ROW = 0.015f
        const val THIGH_AT = 0.20f
        const val FILL = 8
    }

}

/** Which piece of muscle every vertex of [body] is part of: a head is a piece of its own. */
internal fun headsOf(body: BodyAsset): IntArray {
    val of = IntArray(body.positions.size / 3) { it }
    fun root(i: Int): Int {
        var a = i
        while (of[a] != a) {
            of[a] = of[of[a]]
            a = of[a]
        }
        return a
    }
    val tri = body.indices
    for (t in 0 until tri.size / 3) for (k in 1..2) of[root(tri[t * 3 + k])] = root(tri[t * 3])
    // where the mesh is split along a line, both sides are at the same place
    val p = body.positions
    val at = HashMap<Triple<Int, Int, Int>, Int>()
    for (part in body.parts) {
        at.clear()
        for (i in part.vertexStart until part.vertexStart + part.vertexCount) {
            val key = Triple((p[i * 3] * 5000f).roundToInt(), (p[i * 3 + 1] * 5000f).roundToInt(), (p[i * 3 + 2] * 5000f).roundToInt())
            val other = at.put(key, i)
            if (other != null) of[root(i)] = root(other)
        }
    }
    return IntArray(of.size) { root(it) }
}

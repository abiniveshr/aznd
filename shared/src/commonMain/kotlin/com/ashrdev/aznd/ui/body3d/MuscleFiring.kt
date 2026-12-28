package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** What the muscles of a body do in a pose. */
internal class Firing(
    /** 0..1 for every head of [MusclePaths]. */
    val heads: FloatArray,
    /** How much longer (+) or shorter (-) each head is than in the standing body, in shares of its resting length. */
    val stretch: FloatArray,
    /** The same in metres. */
    val change: FloatArray,
    /** What every joint asks for and what the muscles do not give of it, Nm, by the names of [MuscleFiring.joints]. */
    val asked: FloatArray,
    val missing: FloatArray
)

/**
 * Finds out which muscles work in a pose, without being told. The weight of the body and of what it holds, and what the ground gives back, turn every joint; the
 * muscles that cross it must turn it back. A muscle turns a joint by its pull times how far its line passes from the axis, and that is how much shorter the line gets
 * when the joint turns a little. Many sets of pulls hold a joint; people use about the one with the least sum of the third powers of effort (Crowninshield and Brand 1981), which
 * shares the work out over everything that can help: so the secondary muscles come by themselves. Joints under load are also held from both sides.
 */
internal class MuscleFiring(private val rig: PoseRig, val paths: MusclePaths, private val mass: PoseMass) {
    /** A way a joint can turn: [bone] and all after it about an axis that goes with [frame]. */
    private class Freedom(val name: String, val bone: Int, val frame: Int, val axis: FloatArray, val hinge: Boolean, val moved: FloatArray, val group: Int, val slack: Float)

    private val freedoms = ArrayList<Freedom>()
    val joints: List<String> get() = freedoms.map { it.name }
    private val resting = FloatArray(paths.lines.size)
    private val restArm: Array<FloatArray>

    /** The shortest and the longest every line gets when the joints go to their ends. */
    private val shortest: FloatArray
    private val longest: FloatArray

    init {
        fun after(bone: Int): FloatArray {
            val out = FloatArray(rig.count)
            for (b in 0 until rig.count) {
                var a = b
                while (a >= 0 && a != bone) a = rig.parent[a]
                if (a == bone) out[b] = 1f
            }
            return out
        }
        var group = 0
        fun three(name: String, bone: String, frame: String, slack: Float) {
            for ((k, a) in listOf("bend", "side", "turn").withIndex()) {
                val b = rig.index(bone)
                freedoms += Freedom("$name $a", b, rig.index(frame), FloatArray(3) { if (it == k) 1f else 0f }, false, after(b), group, slack)
            }
            group++
        }
        three("waist", "spine_L3", "spine_L4", 12f)
        // the ribs are one cage, so the trunk bends below them
        three("chest", "spine_T12", "spine_L1", 14f)
        three("neck", "spine_C5", "spine_C6", 9f)
        for ((s, e) in PoseRig.END.withIndex()) {
            val clavicle = rig.index("clavicle$e")
            val chest = rig.index("spine_T3")
            freedoms += Freedom("blade lift$e", clavicle, chest, floatArrayOf(0f, 1f, 0f), false, after(clavicle), group, 18f)
            freedoms += Freedom("blade forward$e", clavicle, chest, floatArrayOf(0f, 0f, 1f), false, after(clavicle), group, 18f)
            rig.index("scapula$e").let { freedoms += Freedom("blade spread$e", it, chest, floatArrayOf(0f, 1f, 0f), false, after(it), group, 18f) }
            group++
            three("shoulder$e", "upper_arm$e", "spine_T3", 5f)
            val fore = rig.index("forearm$e")
            freedoms += Freedom("elbow$e", fore, rig.index("upper_arm$e"), rig.elbowAxis[s], true, after(fore), group++, 2.5f)
            val hand = rig.index("hand$e")
            freedoms += Freedom("palm$e", fore, fore, rig.foreWay[s], true, after(hand).also {
                it[rig.index("twist_low$e")] = 0.4f
                it[rig.index("twist_high$e")] = 0.75f
            }, group++, 4f)
            freedoms += Freedom("wrist$e", hand, hand, rig.curlAxis(s), true, after(hand), group, 3f)
            freedoms += Freedom("wrist side$e", hand, hand, PoseRig.unit(PoseRig.cross(rig.curlAxis(s), rig.foreWay[s])), false, after(hand), group++, 6f)
            three("hip$e", "thigh$e", "pelvis", 10f)
            val shin = rig.index("shin$e")
            freedoms += Freedom("knee$e", shin, rig.index("thigh$e"), rig.kneeAxis[s], true, after(shin), group++, 6f)
            val foot = rig.index("foot$e")
            freedoms += Freedom("ankle$e", foot, shin, floatArrayOf(1f, 0f, 0f), true, after(foot), group, 6f)
            freedoms += Freedom("ankle side$e", foot, shin, floatArrayOf(0f, 1f, 0f), false, after(foot), group++, 12f)
        }
        // half of the twist of a thigh or an arm is done by the time its flesh ends
        val still = rig.moved(JointPose.Standing)
        restArm = arms(still, resting, false)
        shortest = resting.copyOf()
        longest = resting.copyOf()
        fun reach(pose: JointPose) {
            val b = rig.moved(pose)
            for ((l, line) in paths.lines.withIndex()) {
                val p = FloatArray(line.count * 3)
                line.at(b, p)
                val d = MuscleLine.length(p, line.count)
                shortest[l] = min(shortest[l], d)
                longest[l] = max(longest[l], d)
            }
        }
        for (a in PoseAxis.entries) if (a != PoseAxis.BELLY_IN && !a.name.startsWith("BODY")) for (end in floatArrayOf(a.low, a.high)) {
            reach(JointPose.Standing.with(a, end * 0.9f))
            if (a == PoseAxis.ELBOW || a == PoseAxis.KNEE) for (more in listOf(PoseAxis.ARM_LIFT to 100f, PoseAxis.HIP to 90f, PoseAxis.HIP to -15f, PoseAxis.PALM_IN to 60f)) reach(JointPose.of(a to end * 0.9f, more))
        }
        for (plane in floatArrayOf(-60f, 0f, 60f, 100f)) for (lift in floatArrayOf(45f, 90f, 150f)) for (turn in floatArrayOf(-60f, 60f)) reach(JointPose.of(PoseAxis.ARM_LIFT to lift, PoseAxis.ARM_PLANE to plane, PoseAxis.ARM_TURN to turn))
    }

    /** How far every line passes from every axis (m, + when it turns the joint the way the axis says), and in [lengths] how long each is. */
    private fun arms(b: PosedBones, lengths: FloatArray, floor: Boolean): Array<FloatArray> {
        val out = Array(freedoms.size) { FloatArray(paths.lines.size) }
        val axes = Array(freedoms.size) { Turn.on(b.turn[freedoms[it].frame], freedoms[it].axis) }
        val h = MuscleLine.HOLDS
        val c = FloatArray(3)
        for ((l, line) in paths.lines.withIndex()) {
            val n = line.count
            val p = FloatArray(n * 3)
            line.at(b, p)
            lengths[l] = MuscleLine.length(p, n)
            val name = paths.heads[line.head].name
            val axial = AXIAL.any { name.startsWith(it) }
            for ((f, free) in freedoms.withIndex()) {
                // what runs along the spine and the neck does not carry the shoulder
                if (axial && free.name.startsWith("blade")) continue
                var crosses = false
                for (i in line.bones.indices) if (line.shares[i] > 0.02f && free.moved[line.bones[i]] != free.moved[line.bones[0]]) {
                    crosses = true
                    break
                }
                if (!crosses) continue
                val w = axes[f]
                val j = free.bone * 3
                var sum = 0f
                var lx = 0f
                var ly = 0f
                var lz = 0f
                for (i in 0 until n) {
                    var x = 0f
                    var y = 0f
                    var z = 0f
                    for (k in 0 until h) {
                        val g = if (i == line.slides) (if (k == 0) free.moved[line.rests] else 0f) else line.shares[i * h + k] * free.moved[line.bones[i * h + k]]
                        if (g <= 0f) continue
                        if (i == line.slides) {
                            val rx = p[i * 3] - b.place[j]
                            val ry = p[i * 3 + 1] - b.place[j + 1]
                            val rz = p[i * 3 + 2] - b.place[j + 2]
                            x += g * (w[1] * rz - w[2] * ry)
                            y += g * (w[2] * rx - w[0] * rz)
                            z += g * (w[0] * ry - w[1] * rx)
                            continue
                        }
                        b.carry(line.bones[i * h + k], line.points[i * 3], line.points[i * 3 + 1], line.points[i * 3 + 2], c)
                        val rx = c[0] - b.place[j]
                        val ry = c[1] - b.place[j + 1]
                        val rz = c[2] - b.place[j + 2]
                        x += g * (w[1] * rz - w[2] * ry)
                        y += g * (w[2] * rx - w[0] * rz)
                        z += g * (w[0] * ry - w[1] * rx)
                    }
                    if (i > 0) {
                        val dx = p[i * 3] - p[i * 3 - 3]
                        val dy = p[i * 3 + 1] - p[i * 3 - 2]
                        val dz = p[i * 3 + 2] - p[i * 3 - 1]
                        val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
                        sum += (dx * (x - lx) + dy * (y - ly) + dz * (z - lz)) / d
                    }
                    lx = x
                    ly = y
                    lz = z
                }
                var arm = -sum
                if (floor && (free.hinge || free.name.startsWith("hip") && free.name.endsWith("bend") && ROUND.any { name.startsWith(it) })) {
                    // a tendon over a bent joint lies on the bone and cannot slip through it to the other side
                    val still = restArm[f][l] * if (free.hinge) 0.8f else 0.55f
                    if (still > 0f) arm = max(arm, still) else if (still < 0f) arm = min(arm, still)
                }
                out[f][l] = arm
            }
        }
        return out
    }

    /** What the body, the load and the ground do to every joint, Nm about its axis. */
    private fun turned(b: PosedBones, load: PoseLoad): FloatArray {
        class Force(val at: FloatArray, val bone: Int, val f: FloatArray)
        val all = ArrayList<Force>()
        for (i in 0 until mass.count) all += Force(mass.centre(i, b), mass.bone(i), floatArrayOf(0f, 0f, -G * mass.weights[i]))
        val held = mass.held(b, load)
        val hands = PoseRig.END.map { rig.index("hand$it") }
        val pull = FloatArray(3) { load.pull[it] * load.kilograms * G / 2f }
        if (load.kilograms > 0f) for (s in 0..1) {
            // who presses a bar pushes his hands apart as well, with about a quarter of the weight, and the bar pushes back
            val apart = if (load.pressed) pull[2] * 0.25f * (if (s == 0) 1f else -1f) else 0f
            all += Force(held[s], if (load.onShoulders) rig.index("spine_T2") else hands[s], floatArrayOf(pull[0] + apart, pull[1], pull[2]))
        }
        val whole = mass.kilograms * G + if (load.pull[2] < -0.7f) load.kilograms * G else 0f
        val centre = mass.centre(b, load)
        when (b.pose.ground) {
            PoseGround.FEET, PoseGround.LEFT_FOOT, PoseGround.RIGHT_FOOT -> {
                val feet = PoseRig.END.map { rig.index("foot$it") }
                val at = (0..1).map { s -> FloatArray(3) { k -> 0.4f * b.sole(s, 0)[k] + 0.3f * b.sole(s, 1)[k] + 0.3f * b.sole(s, 2)[k] } }
                // each foot carries the more the nearer it is to the middle of the weight, one in front of the other or side by side
                val dx = at[1][0] - at[0][0]
                val dy = at[1][1] - at[0][1]
                val right = when (b.pose.ground) {
                    PoseGround.LEFT_FOOT -> 0f
                    PoseGround.RIGHT_FOOT -> 1f
                    else -> (((centre[0] - at[0][0]) * dx + (centre[1] - at[0][1]) * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                }
                val two = b.pose.ground == PoseGround.FEET
                for (s in 0..1) {
                    val share = if (s == 1) right else 1f - right
                    val split = right > 0.02f && right < 0.98f && abs(dy) > 0.25f
                    val front = min(b.sole(s, 0)[1], min(b.sole(s, 3)[1], b.sole(s, 1)[1]))
                    val back = b.sole(s, 0)[1].let { heel -> if (b.sole(s, 0)[2] > 0.02f) b.sole(s, 1)[1] else heel }
                    val y = (if (split) at[s][1] else centre[1]).coerceIn(min(front, back), max(front, back))
                    // two feet push a little to the side, so that the ground pushes towards the hips
                    val ankle = b.joint("foot" + PoseRig.END[s])
                    val hip = b.joint("thigh" + PoseRig.END[s])
                    val aside = if (two) (hip[0] - ankle[0]) / hip[2].coerceAtLeast(0.3f) * 0.8f else 0f
                    all += Force(floatArrayOf(ankle[0], y, 0f), feet[s], floatArrayOf(whole * share * aside, 0f, whole * share))
                }
            }
            PoseGround.HANDS -> for (s in 0..1) all += Force(PoseMass.grip(b, PoseRig.END[s]), hands[s], floatArrayOf(0f, 0f, whole / 2f))
            PoseGround.HANDS_AND_TOES -> {
                val h = PoseRig.END.map { PoseMass.grip(b, it) }
                val t = (0..1).map { b.sole(it, 3) }
                val y0 = (h[0][1] + h[1][1]) / 2f
                val y1 = (t[0][1] + t[1][1]) / 2f
                val feet = ((centre[1] - y0) / (y1 - y0).let { if (abs(it) < 0.1f) 0.1f else it }).coerceIn(0f, 1f)
                for (s in 0..1) {
                    all += Force(h[s], hands[s], (whole * (1f - feet) / 2f).let { floatArrayOf(it * if (s == 0) -0.2f else 0.2f, 0f, it) })
                    all += Force(t[s], rig.index("toes" + PoseRig.END[s]), floatArrayOf(0f, 0f, whole * feet / 2f))
                }
            }
            PoseGround.BENCH, PoseGround.SEAT -> {}
        }
        return FloatArray(freedoms.size) { f ->
            val free = freedoms[f]
            if (carried(free, b.pose.ground)) return@FloatArray 0f
            val w = Turn.on(b.turn[free.frame], free.axis)
            var sum = 0f
            for (o in all) if (free.moved[o.bone] > 0f) {
                val x = o.at[0] - b.place[free.bone * 3]
                val y = o.at[1] - b.place[free.bone * 3 + 1]
                val z = o.at[2] - b.place[free.bone * 3 + 2]
                sum += w[0] * (y * o.f[2] - z * o.f[1]) + w[1] * (z * o.f[0] - x * o.f[2]) + w[2] * (x * o.f[1] - y * o.f[0])
            }
            sum
        }
    }

    /** Whether a bench or a seat holds the joint, so that no muscle has to. */
    private fun carried(f: Freedom, ground: PoseGround): Boolean = when (ground) {
        PoseGround.BENCH -> f.name.substringBefore(' ').let { it in LAID }
        PoseGround.SEAT -> f.name.startsWith("hip") || f.name.startsWith("knee") || f.name.startsWith("ankle")
        else -> false
    }

    fun solve(b: PosedBones, load: PoseLoad): Firing {
        val lines = paths.lines
        val n = lines.size
        val m = freedoms.size
        val lengths = FloatArray(n)
        val arm = arms(b, lengths, true)
        val pull = FloatArray(n) { l ->
            val head = paths.heads[lines[l].head]
            // it is at its best about in the middle of what its joints allow
            val best = 0.5f * resting[l] + 0.25f * (shortest[l] + longest[l])
            val long = (lengths[l] - best) / head.fibre
            val f = max(0.3f, exp(-(long / 0.55f).let { it * it }))
            head.strength / (head.lines.last - head.lines.first + 1) * f
        }
        val turned = turned(b, load)
        // the collarbone lies on the first rib until it is raised, and bands hold the blade from turning down any further than it hangs: what draws them there draws on
        // those, unless the load wants just that
        for ((f, free) in freedoms.withIndex()) {
            val at = if (free.name.startsWith("blade lift")) 0 else if (free.name.startsWith("blade spread")) 2 else continue
            val left = free.name.endsWith("_l")
            val down = if (left) 1f else -1f
            if (rig.blade(b.pose, left)[at] < (if (at == 0) 12f else 15f) && turned[f] * down > -30f) for (l in 0 until n) if (arm[f][l] * down > 0f) arm[f][l] = 0f
        }
        // shoulder blades that lie on a bench cannot get away
        val slack = FloatArray(m) { f -> freedoms[f].slack * (1f + 8f * load.tense.coerceIn(0f, 1f)) * if (b.pose.ground == PoseGround.BENCH && (freedoms[f].name.startsWith("blade lift") || freedoms[f].name.startsWith("blade spread"))) 6f else 1f }
        // what every joint can do in the direction it is asked to
        val able = FloatArray(m) { f ->
            var plus = 0f
            var minus = 0f
            for (l in 0 until n) (arm[f][l] * pull[l]).let { if (it > 0f) plus += it else minus -= it }
            (if (turned[f] <= 0f) plus else minus).coerceAtLeast(4f)
        }
        val rows = Array(m) { f -> if (carried(freedoms[f], b.pose.ground)) FloatArray(n) else FloatArray(n) { arm[f][it] * pull[it] / slack[f] } }
        val aim = FloatArray(m) { -turned[it] / slack[it] }
        val cost = FloatArray(n) { 1f / (paths.heads[lines[it].head].lines.let { r -> r.last - r.first + 1 }) }
        val x = FloatArray(n)
        val least = FloatArray(n) { TONE }
        val want = FloatArray(n)
        val stop = FloatArray(m) { stopped(freedoms[it].name, b.pose) }
        descend(rows, aim, cost, want, least, stop, x)
        // how hard each joint works, and with that how hard it is held from all sides
        val effort = FloatArray(freedoms.last().group + 1)
        for (f in 0 until m) effort[freedoms[f].group] = max(effort[freedoms[f].group], (abs(turned[f]) / able[f]).coerceAtMost(1f))
        val calf = BooleanArray(n) { l -> paths.heads[lines[l].head].name.let { name -> CALF.any { name.startsWith(it) } } }
        for (l in 0 until n) {
            var near = 0f
            for (f in 0 until m) if (abs(arm[f][l]) > 0.004f) near = max(near, effort[freedoms[f].group])
            // what pulls against the load only steadies the joint
            var helps = 0f
            for (f in 0 until m) helps -= arm[f][l] * turned[f] / able[f]
            // and who poses lets no muscle go
            least[l] = TONE + HELD * near * (if (helps > 0f) 1f else 0.25f) + POSED * load.tense.coerceIn(0f, 1f) * (if (calf[l]) 0.12f else 1f)
            // who tenses a muscle on purpose tenses the ones that are short, and lets go of what they stretch
            val short = ((longest[l] - lengths[l]) / (longest[l] - shortest[l]).coerceAtLeast(0.004f)).coerceIn(0f, 1f)
            want[l] = load.tense.coerceIn(0f, 1f) * (0.42f + 0.58f * short * short) * if (calf[l]) 0.35f else 1f
        }
        // what a hand holds, its fingers have to
        val grips = PoseRig.END.withIndex().map { (s, e) ->
            val along = Turn.on(b.turn[rig.index("twist_high$e")], rig.foreWay[s])
            val hang = if (b.pose.ground == PoseGround.HANDS) max(0f, -along[2] * -1f) * mass.kilograms / 2f else 0f
            val out = max(0f, PoseRig.dot(along, FloatArray(3) { load.pull[it] })) * load.kilograms / 2f
            if (load.onShoulders) 0f else (max(hang, out) + 0.2f * load.kilograms / 2f) / GRIP
        }
        for (l in 0 until n) if (paths.heads[lines[l].head].name.startsWith("finger_flexors")) {
            val s = if ("right" in paths.heads[lines[l].head].name) false else true
            least[l] = max(least[l], (grips[if (s) 0 else 1] + 0.12f * b.pose[PoseAxis.FIST, s] / 100f * (1f + 3f * load.tense)).coerceAtMost(0.9f))
        }
        descend(rows, aim, cost, want, least, stop, x)
        // the third power of the effort, as the squares of it with a weight that is the effort itself
        repeat(CUBES) {
            val dear = FloatArray(n) { cost[it] * (0.15f + 1.7f * abs(x[it] - want[it])) }
            descend(rows, aim, dear, want, least, stop, x)
        }
        val missing = FloatArray(m) { f ->
            var sum = 0f
            for (l in 0 until n) sum += rows[f][l] * x[l]
            ((sum - aim[f]) * slack[f]).let { if (it * stop[f] > 0f) 0f else it }
        }
        val heads = FloatArray(paths.heads.size) { h -> paths.heads[h].lines.let { r -> if (r.isEmpty()) 0f else r.map { x[it] }.average().toFloat() } }
        val stretch = FloatArray(paths.heads.size) { h -> paths.heads[h].lines.let { r -> if (r.isEmpty()) 0f else r.map { lengths[it] / resting[it] - 1f }.average().toFloat() } }
        val change = FloatArray(paths.heads.size) { h -> paths.heads[h].lines.let { r -> if (r.isEmpty()) 0f else r.map { lengths[it] - resting[it] }.average().toFloat() } }
        return Firing(heads, stretch, change, turned, missing)
    }

    /**
     * Which way a joint cannot go any further, as the sign of its axis, 0 while it is free. Bones, bands and flesh hold it there: so a locked elbow lets the triceps tense
     * as hard as it likes, and a forearm pressed on the arm the biceps.
     */
    private fun stopped(name: String, pose: JointPose): Float {
        val left = !name.endsWith("_r")
        return when {
            name.startsWith("elbow") -> pose[PoseAxis.ELBOW, left].let { if (it < 5f) 1f else if (it > 116f) -1f else 0f }
            name.startsWith("knee") -> pose[PoseAxis.KNEE, left].let { if (it < 5f) -1f else if (it > 128f) 1f else 0f }
            // the bench takes whatever pushes the blades back, but nothing that draws them forward
            name.startsWith("blade forward") -> if (pose.ground == PoseGround.BENCH) (if (left) 1f else -1f) else 0f
            name.startsWith("palm") -> pose[PoseAxis.PALM_IN, left].let { if (it < -74f) -1f else if (it > 70f) 1f else 0f }
            else -> 0f
        }
    }

    /** The least of |rows x - aim|2 + cost (x - want)2 with [least] <= x <= 1, one number after the other until nothing changes. */
    private fun descend(rows: Array<FloatArray>, aim: FloatArray, cost: FloatArray, want: FloatArray, least: FloatArray, stop: FloatArray, x: FloatArray) {
        val n = x.size
        val touch = Array(n) { l -> rows.indices.filter { rows[it][l] != 0f }.toIntArray() }
        val size = FloatArray(n) { l -> touch[l].sumOf { (rows[it][l] * rows[it][l]).toDouble() }.toFloat() + cost[l] }
        for (l in 0 until n) x[l] = x[l].coerceIn(least[l], 1f)
        val rest = FloatArray(rows.size) { f ->
            var sum = -aim[f]
            for (l in 0 until n) sum += rows[f][l] * x[l]
            sum
        }
        for (round in 0 until ROUNDS) {
            var most = 0f
            for (l in 0 until n) {
                var g = cost[l] * (x[l] - want[l])
                for (f in touch[l]) if (rest[f] * stop[f] <= 0f) g += rows[f][l] * rest[f]
                val to = (x[l] - g / size[l]).coerceIn(least[l], 1f)
                val by = to - x[l]
                if (by == 0f) continue
                x[l] = to
                for (f in touch[l]) rest[f] += rows[f][l] * by
                most = max(most, abs(by))
            }
            if (most < 2e-4f) break
        }
    }

    /** By part of the model: the mean of its heads, each by its size. */
    fun byPart(f: Firing, asset: BodyAsset): Map<String, Float> =
        paths.heads.indices.groupBy { paths.heads[it].part }.entries.associate { (p, all) -> asset.parts[p].name to all.sumOf { (f.heads[it] * paths.heads[it].volume).toDouble() }.toFloat() / all.sumOf { paths.heads[it].volume.toDouble() }.toFloat() }

    /** For checking: the arm of a line about a joint, and the same from its length a little to both sides. */
    internal fun arm(b: PosedBones, line: Int, joint: String): Float = arms(b, FloatArray(paths.lines.size), false)[freedoms.indexOfFirst { it.name == joint }][line]

    private companion object {
        const val G = 9.81f

        /** What a muscle does at rest, and how much of the effort of a joint all muscles round it share. */
        const val TONE = 0.01f
        const val HELD = 0.13f

        /** What every muscle does at least in a body that tenses as hard as it can. */
        const val POSED = 0.32f

        /** The weight one hand can just hold, kg. */
        const val GRIP = 85f
        const val ROUNDS = 400
        const val CUBES = 3
        val AXIAL = listOf("sternocleidomastoid", "scalenes", "deep_neck", "splenius", "erector_spinae", "transversospinales", "abdominal_obliques", "transversus", "rectus_abdominis", "quadratus")

        /** So much stronger than what pulls against them that nobody tenses them hard on flat feet. */
        val CALF = listOf("gastrocnemius", "soleus", "deep_posterior_leg", "fibularis")

        /** Muscles that go round the hip and keep their distance from it however far it bends. */
        val ROUND = listOf("gluteus_maximus", "iliopsoas", "quadriceps", "sartorius", "tensor")
        val LAID = setOf("waist", "chest", "neck", "hip_l", "hip_r", "knee_l", "knee_r", "ankle_l", "ankle_r")
    }
}

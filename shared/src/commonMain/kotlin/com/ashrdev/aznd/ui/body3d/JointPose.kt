package com.ashrdev.aznd.ui.body3d

/**
 * Every way a joint of the body can turn, in degrees as they are measured in a clinic. [rest] is what the standing model has, [low]..[high] the usual range of an
 * adult who is neither stiff nor a gymnast. [sided] ones differ between left and right.
 */
enum class PoseAxis(val label: String, val low: Float, val high: Float, val sided: Boolean = true, val rest: Float = 0f) {
    /** How the whole body lies in space: tipped forward (90 is face down, -90 on the back), and turned to its left. */
    BODY_TIP("Body tip", -100f, 100f, false),
    BODY_TURN("Body turn", -180f, 180f, false),

    WAIST_BEND("Lumbar flexion", -28f, 55f, false),
    WAIST_SIDE("Lumbar side bend", -28f, 28f, false),
    WAIST_TURN("Lumbar rotation", -12f, 12f, false),
    CHEST_BEND("Thoracic flexion", -25f, 40f, false),
    CHEST_SIDE("Thoracic side bend", -25f, 25f, false),
    CHEST_TURN("Thoracic rotation", -35f, 35f, false),
    NECK_BEND("Neck flexion", -60f, 50f, false),
    NECK_SIDE("Neck side bend", -42f, 42f, false),
    NECK_TURN("Neck rotation", -78f, 78f, false),

    /** On top of what the shoulder blade does by itself when the arm goes up. */
    BLADE_LIFT("Scapular elevation", -10f, 38f),
    BLADE_FORWARD("Scapular protraction", -25f, 30f),
    BLADE_SPREAD("Scapular upward rotation", -15f, 25f),

    /** The arm against the ribs: how far it is lifted, towards where (0 to the side, 90 to the front, -90 to the back) and how it is turned about itself (+ outward). */
    ARM_LIFT("Shoulder elevation", 0f, 178f, rest = 5f),
    ARM_PLANE("Plane of elevation", -100f, 140f),
    ARM_TURN("Shoulder rotation", -95f, 100f),
    ELBOW("Elbow flexion", -5f, 148f, rest = 12f),
    PALM_IN("Forearm pronation", -88f, 82f, rest = -70f),
    WRIST("Wrist flexion", -88f, 78f),
    WRIST_SIDE("Ulnar deviation", -22f, 36f),
    FIST("Closed hand", 0f, 100f),

    HIP("Hip flexion", -25f, 128f),
    HIP_SIDE("Hip abduction", -28f, 55f),
    HIP_TURN("Hip rotation", -42f, 48f),
    KNEE("Knee flexion", -4f, 150f),
    ANKLE("Ankle dorsiflexion", -52f, 32f),
    ANKLE_SIDE("Ankle inversion", -20f, 35f),
    TOES("Toe extension", -35f, 68f),

    /** How far the belly is drawn in, 0..100. */
    BELLY_IN("Belly drawn in", 0f, 100f, false);

    fun hold(value: Float): Float = if (value.isNaN()) rest else value.coerceIn(low, high)
}

/**
 * Where a hand has to be, for poses that hold something: metres from the shoulder in arm lengths, as the room sees it: [out] to the side, [front] and [up]. The elbow
 * goes towards ([poleOut], [poleFront], [poleUp]). The angles of the arm are found from that; [share] mixes them with the ones of the pose.
 */
data class HandGoal(val out: Float, val front: Float, val up: Float, val poleOut: Float = 0.3f, val poleFront: Float = -0.3f, val poleUp: Float = -1f, val share: Float = 1f) {
    internal fun towards(o: HandGoal, t: Float): HandGoal {
        fun m(a: Float, b: Float) = a + (b - a) * t
        return HandGoal(m(out, o.out), m(front, o.front), m(up, o.up), m(poleOut, o.poleOut), m(poleFront, o.poleFront), m(poleUp, o.poleUp), m(share, o.share))
    }
}

/** What carries the body. */
enum class PoseGround {
    /** Both feet on the floor. */
    FEET,
    LEFT_FOOT,
    RIGHT_FOOT,

    /** Hands and toes on the floor. */
    HANDS_AND_TOES,

    /** Hanging by the hands. */
    HANDS,

    /** On the back on a bench, the feet on the floor. */
    BENCH,

    /** The knees on a pad or the body on a seat: the legs carry nothing. */
    SEAT
}

/**
 * How a body stands, as data: an angle for every [PoseAxis] that is not as in the standing model, left and right on their own. What is missing is at rest.
 * Two poses can be mixed ([towards]), and a pose goes to text and back ([toString], [parse]), so a movement is a list of poses with times ([PoseTrack]).
 */
data class JointPose(
    val left: Map<PoseAxis, Float> = emptyMap(),
    val right: Map<PoseAxis, Float> = emptyMap(),
    val ground: PoseGround = PoseGround.FEET,
    /** Turns the ankles so that the soles are flat, and tips the body until it stands over its feet. */
    val balanced: Boolean = false,
    /** Where the hands go; null leaves the arms to their angles. */
    val leftHand: HandGoal? = null,
    val rightHand: HandGoal? = null
) {
    operator fun get(axis: PoseAxis, onLeft: Boolean = true): Float = axis.hold((if (onLeft || !axis.sided) left[axis] else right[axis]) ?: axis.rest)

    fun with(axis: PoseAxis, value: Float): JointPose = copy(left = left + (axis to value), right = if (axis.sided) right + (axis to value) else right)

    fun with(axis: PoseAxis, onLeft: Boolean, value: Float): JointPose =
        if (!axis.sided) with(axis, value) else if (onLeft) copy(left = left + (axis to value)) else copy(right = right + (axis to value))

    val isStanding: Boolean get() = leftHand == null && rightHand == null && ground == PoseGround.FEET && PoseAxis.entries.all { get(it) == it.rest && get(it, false) == it.rest }

    /** Left and right changed over. */
    fun mirrored(): JointPose {
        val middle = left.filterKeys { !it.sided }.mapValues { (a, v) -> if (a in TURNS) -v else v }
        val side = when (ground) {
            PoseGround.LEFT_FOOT -> PoseGround.RIGHT_FOOT
            PoseGround.RIGHT_FOOT -> PoseGround.LEFT_FOOT
            else -> ground
        }
        return copy(left = middle + right.filterKeys { it.sided }, right = left.filterKeys { it.sided }, ground = side, leftHand = rightHand, rightHand = leftHand)
    }

    /** [share] of the way to [other]: 0 is this pose, 1 the other. */
    fun towards(other: JointPose, share: Float): JointPose {
        val t = share.coerceIn(0f, 1f)
        if (t == 0f) return this
        if (t == 1f) return other
        fun mix(onLeft: Boolean): Map<PoseAxis, Float> {
            val a = if (onLeft) left else right
            val b = if (onLeft) other.left else other.right
            return (a.keys + b.keys).associateWith { k -> get(k, onLeft).let { it + (other[k, onLeft] - it) * t } }
        }
        fun hand(a: HandGoal?, b: HandGoal?): HandGoal? = when {
            a != null && b != null -> a.towards(b, t)
            a != null -> a.copy(share = a.share * (1f - t))
            else -> b?.copy(share = b.share * t)
        }
        return JointPose(mix(true), mix(false), if (t < 0.5f) ground else other.ground, if (t < 0.5f) balanced else other.balanced, hand(leftHand, other.leftHand), hand(rightHand, other.rightHand))
    }

    override fun toString(): String {
        val words = ArrayList<String>()
        for (a in PoseAxis.entries) {
            val l = left[a]
            val r = if (a.sided) right[a] else l
            if (l == null && r == null) continue
            if (l == r) words += "${a.name}=$l" else {
                if (l != null) words += "L:${a.name}=$l"
                if (r != null) words += "R:${a.name}=$r"
            }
        }
        for ((side, g) in listOf("L" to leftHand, "R" to rightHand)) if (g != null) words += "$side:HAND=" + listOf(g.out, g.front, g.up, g.poleOut, g.poleFront, g.poleUp, g.share).joinToString("/")
        words += "ON=${ground.name}"
        if (balanced) words += "BALANCED"
        return words.joinToString(" ")
    }

    companion object {
        val Standing = JointPose()
        private val TURNS = setOf(PoseAxis.BODY_TURN, PoseAxis.WAIST_SIDE, PoseAxis.WAIST_TURN, PoseAxis.CHEST_SIDE, PoseAxis.CHEST_TURN, PoseAxis.NECK_SIDE, PoseAxis.NECK_TURN)

        /** The same on both sides. */
        fun of(vararg angles: Pair<PoseAxis, Float>, ground: PoseGround = PoseGround.FEET, balanced: Boolean = false, hands: HandGoal? = null): JointPose =
            JointPose(angles.toMap(), angles.filter { it.first.sided }.toMap(), ground, balanced, hands, hands)

        /** Reads what [toString] writes; words it does not know are left out. */
        fun parse(text: String): JointPose {
            var pose = Standing
            for (word in text.split(" ")) {
                val name = word.substringBefore('=')
                val value = word.substringAfter('=', "")
                if (word == "BALANCED") pose = pose.copy(balanced = true)
                if (name == "ON") PoseGround.entries.firstOrNull { it.name == value }?.let { pose = pose.copy(ground = it) }
                if (name.endsWith("HAND")) {
                    val v = value.split("/").mapNotNull { it.toFloatOrNull() }
                    if (v.size == 7) HandGoal(v[0], v[1], v[2], v[3], v[4], v[5], v[6]).let { g ->
                        if (!name.startsWith("R:")) pose = pose.copy(leftHand = g)
                        if (!name.startsWith("L:")) pose = pose.copy(rightHand = g)
                    }
                    continue
                }
                val axis = PoseAxis.entries.firstOrNull { it.name == name.substringAfter(':') } ?: continue
                val number = value.toFloatOrNull() ?: continue
                pose = when {
                    name.startsWith("L:") -> pose.with(axis, true, number)
                    name.startsWith("R:") -> pose.with(axis, false, number)
                    else -> pose.with(axis, number)
                }
            }
            return pose
        }
    }
}

/** A movement: poses at times in seconds, in order. Between two of them the body goes smoothly from one to the next. */
data class PoseTrack(val keys: List<Pair<Float, JointPose>>, val loop: Boolean = true) {
    val length: Float get() = keys.lastOrNull()?.first ?: 0f

    fun at(time: Float): JointPose {
        if (keys.isEmpty()) return JointPose.Standing
        val t = if (loop && length > 0f) time.mod(length) else time
        val next = keys.indexOfFirst { it.first >= t }
        if (next <= 0) return if (next == 0) keys.first().second else keys.last().second
        val (t0, a) = keys[next - 1]
        val (t1, b) = keys[next]
        val s = ((t - t0) / (t1 - t0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        return a.towards(b, s * s * (3f - 2f * s))
    }
}

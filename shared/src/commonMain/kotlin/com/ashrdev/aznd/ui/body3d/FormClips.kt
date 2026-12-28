package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.platform.AppAssets
import kotlin.math.floor

/** Where to look from to see what a form is about, in the space of the model: metres from the floor, x to the left of the body, y to the back, z up. */
data class FormView(val center: List<Float>, val from: List<Float>, val height: Float)

/** One way to do an exercise: the right one ([mistake] is false) or one with a common mistake, whose [label] says what is wrong and [region] where. */
class FormClip internal constructor(
    val id: String,
    val label: String,
    val region: String,
    val seconds: Float,
    val view: FormView?,
    private val ground: PoseGround,
    private val left: Map<PoseAxis, FloatArray>,
    private val right: Map<PoseAxis, FloatArray>,
    private val hands: List<List<FloatArray>>
) {
    val mistake: Boolean get() = id != RIGHT

    /** How the body stands at [time] seconds; the movement goes round and round. */
    fun at(time: Float): JointPose {
        val t = if (seconds > 0f) (time / seconds).mod(1f) else 0f
        fun hand(s: Int): HandGoal = hands[s].map { of(it, t) / 100f }.let { HandGoal(it[0], it[1], it[2], it[3], it[4], it[5]) }
        return JointPose(left.mapValues { of(it.value, t) }, right.mapValues { of(it.value, t) }, ground, ground == PoseGround.FEET, hand(0), hand(1))
    }

    companion object {
        const val RIGHT = "good"

        /** The value at [t] (0..1) of a line that runs evenly and smoothly through [keys] and comes back to where it began. */
        internal fun of(keys: FloatArray, t: Float): Float {
            val n = keys.size
            if (n == 1) return keys[0]
            val x = t * n
            val i = floor(x).toInt()
            val s = x - i
            val a = keys[(i - 1 + n) % n]
            val b = keys[i % n]
            val c = keys[(i + 1) % n]
            val d = keys[(i + 2) % n]
            return 0.5f * (2f * b + (c - a) * s + (2f * a - 5f * b + 4f * c - d) * s * s + (3f * b - a - 3f * c + d) * s * s * s)
        }
    }
}

/** How an exercise is done, right and wrong. The movements are made from those of talktofit-3d-exercises (see licenses/). */
class FormGuide internal constructor(val name: String, val muscles: List<Pair<String, Float>>, val load: PoseLoad, val clips: List<FormClip>) {
    /** [muscles] as the app knows them. */
    val known: Map<Muscle, Float> = muscles.flatMap { (name, much) -> MUSCLES[name].orEmpty().map { it to much } }.toMap()
    val right: FormClip get() = clips.first { !it.mistake }
    val mistakes: List<FormClip> get() = clips.filter { it.mistake }

    companion object {
        /** The guide with this [id], or null when there is none. */
        fun load(id: String): FormGuide? = try {
            read(AppAssets.readText("form/$id.txt"))
        } catch (e: Exception) {
            null
        }

        internal fun read(text: String): FormGuide {
            val blocks = text.replace("\r", "").split("\n\n").map { b -> b.lines().filter { it.isNotBlank() } }.filter { it.isNotEmpty() }
            val head = blocks[0]
            fun word(key: String) = head.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')
            val muscles = word("muscles").orEmpty().split(",").mapNotNull { m -> m.substringAfter(':', "").toFloatOrNull()?.let { m.substringBefore(':') to it } }
            val held = word("holds").orEmpty()
            val load = when {
                held.isEmpty() -> PoseLoad.None
                "pull-up" in held -> PoseLoad(gear = PoseGear.PULL_UP_BAR)
                else -> {
                    val gear = when {
                        "goblet" in held || "cup" in held -> PoseGear.ONE_DUMBBELL
                        "dumbbell" in held -> PoseGear.DUMBBELLS
                        "light" in held -> PoseGear.LIGHT_BARBELL
                        else -> PoseGear.BARBELL
                    }
                    PoseLoad(if (gear == PoseGear.BARBELL) 80f else 24f, onShoulders = "shoulders" in held, pressed = "pressed" in held, gear = gear)
                }
            }
            return FormGuide(head[0], muscles, load, blocks.drop(1).map(::clip))
        }

        private fun clip(lines: List<String>): FormClip {
            val head = lines[0].substringAfter('=').split("|")
            val left = HashMap<String, FloatArray>()
            val right = HashMap<String, FloatArray>()
            for (line in lines.drop(1)) {
                val name = line.substringBefore('=')
                val keys = line.substringAfter('=').split(" ").map { it.toFloat() }.toFloatArray()
                if (!name.startsWith("R:")) left[name.substringAfter(':')] = keys
                if (!name.startsWith("L:")) right[name.substringAfter(':')] = keys
            }
            fun angles(of: Map<String, FloatArray>) = PoseAxis.entries.mapNotNull { a -> of[a.name]?.let { a to it } }.toMap()
            fun hand(of: Map<String, FloatArray>) = HAND.map { of[it] ?: floatArrayOf(0f) }
            val v = head.getOrNull(5).orEmpty().split(" ").mapNotNull { it.toFloatOrNull() }
            val view = if (v.size == 7) FormView(listOf(v[0], -v[2], v[1]), listOf(v[3], -v[5], v[4]), v[6]) else null
            return FormClip(head[0], head[1], head[2], head[3].toFloat(), view, PoseGround.valueOf(head[4]), angles(left), angles(right), listOf(hand(left), hand(right)))
        }

        private val MUSCLES: Map<String, List<Muscle>> = mapOf(
            "Chest" to listOf(Muscle.UPPER_CHEST, Muscle.CHEST, Muscle.LOWER_CHEST), "Front Delts" to listOf(Muscle.FRONT_DELTS), "Side Delts" to listOf(Muscle.SIDE_DELTS),
            "Rear Delts" to listOf(Muscle.REAR_DELTS), "Triceps" to listOf(Muscle.TRICEPS), "Biceps" to listOf(Muscle.BICEPS, Muscle.BRACHIALIS), "Forearms" to listOf(Muscle.FOREARMS),
            "Neck" to listOf(Muscle.NECK), "Traps" to listOf(Muscle.TRAPS), "Upper Back" to listOf(Muscle.UPPER_BACK), "Lats" to listOf(Muscle.LATS),
            "Lower Back" to listOf(Muscle.LOWER_BACK), "Core" to listOf(Muscle.ABS, Muscle.OBLIQUES), "Obliques" to listOf(Muscle.OBLIQUES), "Hip Flexors" to listOf(Muscle.HIP_FLEXORS),
            "Glutes" to listOf(Muscle.GLUTES), "Quads" to listOf(Muscle.QUADS), "Hamstrings" to listOf(Muscle.HAMSTRINGS), "Adductors" to listOf(Muscle.ADDUCTORS),
            "Abductors" to listOf(Muscle.ABDUCTORS), "Calves" to listOf(Muscle.CALVES), "Tibialis" to listOf(Muscle.TIBIALIS_ANTERIOR)
        )

        private val HAND = listOf("out", "front", "up", "pout", "pfront", "pup")
    }
}

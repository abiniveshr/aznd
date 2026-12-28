package com.ashrdev.aznd.ui.body3d

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.ashrdev.aznd.domain.workout.Muscle

/** How the bodies in the app stand, what they hold, and what their muscles do for it. */
object PoseStudio {
    var pose by mutableStateOf(JointPose.Standing)
    var load by mutableStateOf(PoseLoad.None)

    /** How far from standing to the pose, 0..1. */
    var amount by mutableStateOf(1f)

    /** The movement that is shown instead of a pose, and how far it is, in seconds. */
    var show by mutableStateOf<FormShow?>(null)
    var time by mutableStateOf(0f)

    /** How fast it runs: 1 as in the gym, 0 stands still. */
    var speed by mutableStateOf(1f)

    /** Whether all of the movement is worked out, so that it can run. */
    var running by mutableStateOf(false)
        internal set

    /** How hard every muscle works in the pose shown last, 0..1, by part name ("biceps_brachii_left"). */
    var activation by mutableStateOf<Map<String, Float>>(emptyMap())
        internal set

    /** The same for the muscles of the app: the harder working side of each, by how large its parts are. */
    val work: Map<Muscle, Float>
        get() = activation.entries.mapNotNull { (name, much) -> BodyParts.info(name, false, BodyParts.sideOf(name)).muscle?.let { it to much } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, all) -> all.max() }

    /** [style] with every muscle in the colour of its work: dark at rest, through red and orange to yellow where it gives all it has. */
    fun fire(style: BodyStyle): BodyStyle = style.copy(muscleBase = style.muscleBase.copy(color = COLD), byGroup = emptyMap(), byMuscle = emptyMap(), byPart = activation.mapValues { (_, much) -> PartStyle(heat(much)) })

    fun heat(much: Float): Color {
        val t = much.coerceIn(0f, 1f)
        return if (t < 0.45f) lerp(COLD, WARM, t / 0.45f) else lerp(WARM, HOT, (t - 0.45f) / 0.55f)
    }

    private val COLD = Color(0xFF4A3B45)
    private val WARM = Color(0xFFC4332B)
    private val HOT = Color(0xFFFFC02E)

    /** Takes a pose of the app with what belongs to it. */
    fun take(of: BodyPoses) {
        pose = of.pose
        load = of.load
    }

    /** What has to be worked out, null for a body that simply stands. */
    internal val ask: PoseAsk?
        get() = PoseAsk(JointPose.Standing.towards(pose, amount), load).takeIf { !it.pose.isStanding || it.load != PoseLoad.None }
}

/** An exercise that is shown moving, with what is held. [known] says how much each muscle has to do with it, 1 for the one that works hardest. */
data class FormShow(val clip: FormClip, val load: PoseLoad, val known: Map<Muscle, Float> = emptyMap())

internal data class PoseAsk(val pose: JointPose, val load: PoseLoad)

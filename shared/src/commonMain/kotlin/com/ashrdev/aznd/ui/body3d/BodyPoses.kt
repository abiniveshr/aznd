package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.ui.body3d.PoseAxis.*

/** The poses the app knows, as angles and places for the hands, each with what is held and how hard the body tenses. */
enum class BodyPoses(val label: String, val pose: JointPose, val load: PoseLoad = PoseLoad.None) {
    STANDING("Standing", JointPose.Standing),
    RELAXED(
        "Relaxed",
        JointPose.of(ARM_LIFT to 9f, ARM_PLANE to 25f, ELBOW to 20f, PALM_IN to 5f, FIST to 28f, HIP_TURN to 9f, HIP_SIDE to 4f, CHEST_BEND to 3f, balanced = true)
            .with(HIP, false, 10f).with(KNEE, false, 17f).with(HIP_TURN, false, 20f)
    ),
    FRONT_DOUBLE_BICEPS(
        "Front double biceps",
        JointPose.of(
            ARM_LIFT to 94f, ARM_PLANE to 6f, ARM_TURN to 78f, ELBOW to 126f, PALM_IN to -84f, WRIST to 6f, FIST to 100f, BLADE_FORWARD to 6f, CHEST_BEND to -7f, NECK_BEND to 3f,
            HIP_SIDE to 9f, HIP_TURN to 20f, balanced = true
        ),
        PoseLoad(tense = 0.8f)
    ),
    BACK_DOUBLE_BICEPS(
        "Back double biceps",
        JointPose.of(
            ARM_LIFT to 96f, ARM_PLANE to -2f, ARM_TURN to 82f, ELBOW to 122f, PALM_IN to -84f, WRIST to 4f, FIST to 100f, BLADE_FORWARD to -12f, CHEST_BEND to -15f, WAIST_BEND to -6f,
            HIP_SIDE to 5f, HIP_TURN to 14f, balanced = true
        ).with(HIP, false, -14f).with(KNEE, false, 20f).with(TOES, false, 42f),
        PoseLoad(tense = 0.8f)
    ),
    SIDE_CHEST(
        "Side chest",
        JointPose.of(FIST to 70f, PALM_IN to -70f, BLADE_LIFT to 4f, CHEST_BEND to -14f, WAIST_BEND to -4f, HIP_TURN to 6f, balanced = true).with(PALM_IN, false, 60f)
            .with(HIP, true, 22f).with(KNEE, true, 42f).with(TOES, true, 34f)
            .copy(leftHand = HandGoal(-0.26f, 0.50f, -0.52f, 0.5f, -0.6f, -0.5f), rightHand = HandGoal(-0.38f, 0.56f, -0.50f, 1f, 0.1f, -0.4f)),
        PoseLoad(tense = 0.8f)
    ),
    FRONT_LAT_SPREAD(
        "Front lat spread",
        JointPose.of(
            BLADE_FORWARD to 24f, BLADE_LIFT to 5f, BLADE_SPREAD to 12f, CHEST_BEND to 4f, FIST to 85f, PALM_IN to 40f, WRIST to 30f, HIP_SIDE to 9f, HIP_TURN to 18f, balanced = true,
            hands = HandGoal(-0.06f, 0.06f, -0.60f, 1f, 0.35f, -0.1f)
        ),
        PoseLoad(tense = 0.7f)
    ),
    BACK_LAT_SPREAD(
        "Back lat spread",
        JointPose.of(
            BLADE_FORWARD to 24f, BLADE_LIFT to 3f, BLADE_SPREAD to 14f, CHEST_BEND to 2f, FIST to 85f, PALM_IN to 40f, WRIST to 30f, HIP_SIDE to 5f, HIP_TURN to 12f, balanced = true,
            hands = HandGoal(-0.06f, 0.08f, -0.60f, 1f, 0.35f, -0.1f)
        ).with(HIP, false, -14f).with(KNEE, false, 20f).with(TOES, false, 42f),
        PoseLoad(tense = 0.7f)
    ),
    SIDE_TRICEPS(
        "Side triceps",
        JointPose.of(FIST to 60f, CHEST_BEND to -8f, CHEST_TURN to 8f, balanced = true).with(ARM_LIFT, true, 20f).with(ARM_PLANE, true, -72f).with(ARM_TURN, true, 5f).with(ELBOW, true, 0f).with(PALM_IN, true, 10f).with(BLADE_LIFT, true, -6f)
            .with(PALM_IN, false, 10f).with(HIP, true, 20f).with(KNEE, true, 38f).with(TOES, true, 32f)
            .copy(rightHand = HandGoal(-0.46f, -0.30f, -0.72f, 1f, -0.6f, 0f)),
        PoseLoad(tense = 0.8f)
    ),
    MOST_MUSCULAR(
        "Most muscular",
        JointPose.of(
            CHEST_BEND to 18f, WAIST_BEND to 8f, NECK_BEND to -8f, BLADE_LIFT to 14f, BLADE_FORWARD to 14f, FIST to 100f, PALM_IN to 20f, WRIST to 20f, HIP to 14f, KNEE to 14f, HIP_SIDE to 9f, HIP_TURN to 16f,
            balanced = true, hands = HandGoal(-0.18f, 0.52f, -0.50f, 1f, 0.2f, 0.15f)
        ),
        PoseLoad(tense = 1f)
    ),
    VACUUM(
        "Vacuum",
        JointPose.of(BELLY_IN to 100f, CHEST_BEND to -12f, FIST to 40f, PALM_IN to 30f, NECK_BEND to 6f, HIP_SIDE to 5f, HIP_TURN to 12f, balanced = true, hands = HandGoal(-0.20f, -0.06f, 0.36f, 1f, 0.25f, 0.5f)),
        PoseLoad(tense = 0.5f)
    ),

    CURL_BOTTOM("Curl, bottom", JointPose.of(PALM_IN to -80f, FIST to 100f, balanced = true, hands = HandGoal(0.10f, 0.02f, -1.04f, 0.2f, -1f, 0f)), PoseLoad(24f)),
    CURL_TOP("Curl, top", JointPose.of(ARM_LIFT to 14f, ARM_PLANE to 70f, ELBOW to 122f, PALM_IN to -80f, FIST to 100f, WRIST to 8f, balanced = true), PoseLoad(24f)),
    BENCH_PRESS_BOTTOM(
        "Bench press, bottom",
        JointPose.of(BODY_TIP to -90f, CHEST_BEND to -10f, BLADE_FORWARD to -14f, HIP to -4f, HIP_SIDE to 22f, KNEE to 82f, FIST to 100f, PALM_IN to 75f, WRIST to -12f, ground = PoseGround.BENCH, hands = HandGoal(0.42f, 0.24f, 0.40f, 1f, 0.42f, -0.6f)),
        PoseLoad(80f, pressed = true)
    ),
    BENCH_PRESS_TOP(
        "Bench press, top",
        JointPose.of(BODY_TIP to -90f, CHEST_BEND to -10f, BLADE_FORWARD to -8f, HIP to -4f, HIP_SIDE to 22f, KNEE to 82f, FIST to 100f, PALM_IN to 75f, WRIST to -12f, ground = PoseGround.BENCH, hands = HandGoal(0.36f, 0.01f, 0.93f, 1f, 0.3f, -0.2f)),
        PoseLoad(80f, pressed = true)
    ),
    SQUAT_BOTTOM(
        "Squat, bottom",
        JointPose.of(HIP to 108f, HIP_SIDE to 24f, HIP_TURN to 14f, KNEE to 118f, CHEST_BEND to -6f, NECK_BEND to -20f, FIST to 100f, PALM_IN to 40f, balanced = true, hands = HandGoal(0.36f, 0.00f, 0.03f, 0.3f, -0.6f, -1f)),
        PoseLoad(100f, onShoulders = true)
    ),
    SQUAT_TOP(
        "Squat, top",
        JointPose.of(HIP to 6f, HIP_SIDE to 12f, HIP_TURN to 14f, KNEE to 6f, CHEST_BEND to -4f, FIST to 100f, PALM_IN to 40f, balanced = true, hands = HandGoal(0.36f, 0.00f, 0.03f, 0.3f, -0.6f, -1f)),
        PoseLoad(100f, onShoulders = true)
    ),
    DEADLIFT_BOTTOM(
        "Deadlift, bottom",
        JointPose.of(HIP to 127f, HIP_SIDE to 10f, HIP_TURN to 10f, KNEE to 86f, WAIST_BEND to 12f, CHEST_BEND to 2f, NECK_BEND to -22f, FIST to 100f, PALM_IN to 60f, balanced = true, hands = HandGoal(0.02f, 0.02f, -1.04f, 0.2f, -1f, 0f)),
        PoseLoad(120f)
    ),
    DEADLIFT_TOP(
        "Deadlift, top",
        JointPose.of(HIP to 0f, HIP_SIDE to 7f, HIP_TURN to 8f, KNEE to 2f, CHEST_BEND to -3f, FIST to 100f, PALM_IN to 60f, balanced = true, hands = HandGoal(0.04f, 0.06f, -1.04f, 0.2f, -1f, 0f)),
        PoseLoad(120f)
    ),
    OVERHEAD_PRESS_BOTTOM("Overhead press, bottom", JointPose.of(CHEST_BEND to -8f, FIST to 100f, PALM_IN to 75f, WRIST to -20f, HIP_SIDE to 6f, HIP_TURN to 8f, balanced = true, hands = HandGoal(0.12f, 0.30f, 0.06f, 0.4f, 0.4f, -1f)), PoseLoad(40f, pressed = true)),
    OVERHEAD_PRESS_TOP("Overhead press, top", JointPose.of(CHEST_BEND to -8f, FIST to 100f, PALM_IN to 75f, WRIST to -12f, HIP_SIDE to 6f, HIP_TURN to 8f, balanced = true, hands = HandGoal(0.16f, 0.03f, 1.0f, 1f, 0.4f, 0f)), PoseLoad(40f, pressed = true)),
    PULL_UP_BOTTOM("Pull-up, bottom", JointPose.of(KNEE to 45f, FIST to 100f, PALM_IN to 70f, BLADE_LIFT to 10f, ground = PoseGround.HANDS, balanced = true, hands = HandGoal(0.42f, 0.10f, 0.95f, 1f, 0.3f, 0f))),
    PULL_UP_TOP("Pull-up, top", JointPose.of(KNEE to 55f, HIP to 4f, CHEST_BEND to -12f, FIST to 100f, PALM_IN to 70f, BLADE_LIFT to -8f, ground = PoseGround.HANDS, balanced = true, hands = HandGoal(0.42f, 0.26f, 0.26f, 1f, -0.1f, -1f))),
    ROW_BOTTOM("Row, bottom", JointPose.of(HIP to 66f, HIP_SIDE to 6f, KNEE to 28f, NECK_BEND to -18f, FIST to 100f, PALM_IN to 65f, BLADE_FORWARD to 8f, balanced = true, hands = HandGoal(0.05f, 0.02f, -1.04f, 0.3f, -1f, 0f)), PoseLoad(60f)),
    ROW_TOP("Row, top", JointPose.of(HIP to 66f, HIP_SIDE to 6f, KNEE to 28f, NECK_BEND to -18f, FIST to 100f, PALM_IN to 65f, BLADE_FORWARD to -18f, balanced = true, hands = HandGoal(0.10f, -0.22f, -0.42f, 0.5f, -0.5f, 1f)), PoseLoad(60f)),
    LATERAL_RAISE_BOTTOM("Lateral raise, bottom", JointPose.of(PALM_IN to 5f, FIST to 100f, balanced = true, hands = HandGoal(0.14f, 0.02f, -1.04f, 0.2f, -1f, 0f)), PoseLoad(16f)),
    LATERAL_RAISE_TOP("Lateral raise, top", JointPose.of(ARM_LIFT to 88f, ARM_PLANE to 8f, ELBOW to 16f, PALM_IN to 5f, FIST to 100f, balanced = true), PoseLoad(16f)),
    PUSH_UP_BOTTOM("Push-up, bottom", JointPose.of(BODY_TIP to 82f, TOES to 58f, NECK_BEND to -12f, WRIST to -87f, PALM_IN to 75f, BLADE_FORWARD to -10f, ground = PoseGround.HANDS_AND_TOES, hands = HandGoal(0.40f, -0.32f, -0.48f, 0.8f, -0.9f, 0.6f))),
    PUSH_UP_TOP("Push-up, top", JointPose.of(BODY_TIP to 72f, TOES to 58f, NECK_BEND to -12f, WRIST to -78f, PALM_IN to 75f, BLADE_FORWARD to 8f, ground = PoseGround.HANDS_AND_TOES, hands = HandGoal(0.08f, -0.02f, -0.96f, 0.5f, -1f, 0f))),
    LUNGE_BOTTOM(
        "Lunge, bottom",
        JointPose.of(PALM_IN to 5f, FIST to 100f).with(HIP, true, 92f).with(KNEE, true, 92f).with(HIP, false, -12f).with(KNEE, false, 84f).with(TOES, false, 55f).copy(balanced = true, leftHand = HandGoal(0.12f, 0.02f, -1.04f, 0.2f, -1f, 0f), rightHand = HandGoal(0.12f, 0.02f, -1.04f, 0.2f, -1f, 0f)),
        PoseLoad(30f)
    ),
    LUNGE_TOP(
        "Lunge, top",
        JointPose.of(PALM_IN to 5f, FIST to 100f).with(HIP, true, 34f).with(KNEE, true, 18f).with(HIP, false, -20f).with(KNEE, false, 12f).with(TOES, false, 45f).copy(balanced = true, leftHand = HandGoal(0.12f, 0.02f, -1.04f, 0.2f, -1f, 0f), rightHand = HandGoal(0.12f, 0.02f, -1.04f, 0.2f, -1f, 0f)),
        PoseLoad(30f)
    ),
    CALF_RAISE_BOTTOM("Calf raise, bottom", JointPose.of(ARM_LIFT to 6f, PALM_IN to 5f, balanced = true)),
    CALF_RAISE_TOP("Calf raise, top", JointPose.of(ARM_LIFT to 6f, PALM_IN to 5f, TOES to 38f, balanced = true));

    companion object {
        /** From the lower to the upper end of an exercise and back. */
        fun repetition(bottom: BodyPoses, top: BodyPoses, seconds: Float = 3f): PoseTrack = PoseTrack(listOf(0f to bottom.pose, seconds * 0.4f to top.pose, seconds * 0.5f to top.pose, seconds to bottom.pose))
    }
}

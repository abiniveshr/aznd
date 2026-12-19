package com.ashrdev.aznd.ui.workout.session

import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.domain.workout.ExerciseType
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.domain.workout.SetCard
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.SetTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionRecapTest {
    private val bench = Exercise(id = 1, name = "Bench", type = ExerciseType.WEIGHTED, primaryMuscle = Muscle.CHEST)
    private val dips = Exercise(id = 2, name = "Dips", type = ExerciseType.BODYWEIGHT_REPS, primaryMuscle = Muscle.TRICEPS)
    private val plank = Exercise(id = 3, name = "Plank", type = ExerciseType.TIME_HELD, primaryMuscle = Muscle.ABS)

    @Test fun recapListsSetsAndBestSetPerExercise() {
        val cards = listOf(
            SetCard(1L, listOf(
                SetRow(id = 1, exerciseId = 1, weightKg = 40.0, reps = 10, tag = SetTag.WARMUP),
                SetRow(id = 2, exerciseId = 1, weightKg = 80.0, reps = 5),
                SetRow(id = 3, exerciseId = 1, weightKg = 80.0, reps = 8),
                SetRow(id = 4, exerciseId = 1)
            )),
            SetCard(2L, listOf(SetRow(id = 5, exerciseId = 2, reps = 12), SetRow(id = 6, exerciseId = 2, reps = 9, weightKg = 10.0))),
            SetCard(3L, listOf(SetRow(id = 7, exerciseId = 3)))
        )
        val recap = buildRecap(cards, listOf(bench, dips, plank).associateBy { it.id })
        assertEquals(listOf("Bench", "Dips", "Plank"), recap.map { it.name })
        assertEquals(listOf(3, 2, 0), recap.map { it.sets })
        assertEquals("80 kg x 8", recap[0].best)
        assertEquals("12 reps", recap[1].best)
        assertNull(recap[2].best)
    }

    @Test fun timedHoldsReportTheirLongestHold() {
        val rows = listOf(SetRow(id = 1, exerciseId = 3, durationSec = 30), SetRow(id = 2, exerciseId = 3, durationSec = 45))
        assertEquals("45 s", bestSetText(ExerciseType.TIME_HELD, rows))
    }
}

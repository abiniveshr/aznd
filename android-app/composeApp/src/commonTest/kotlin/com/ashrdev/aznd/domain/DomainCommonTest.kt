package com.ashrdev.aznd.domain

import com.ashrdev.aznd.domain.nutrition.MacroGoals
import com.ashrdev.aznd.domain.workout.ClassicEpley
import com.ashrdev.aznd.domain.workout.WeightDependentEpley
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs on every target (Android host + desktop JVM) to prove the shared domain code behaves the same. */
class DomainCommonTest {
    @Test fun classicEpley() {
        assertEquals(100.0 * (1 + 10 / 30.0), ClassicEpley.estimate(100.0, 10.0), 1e-9)
        assertEquals(80.0, ClassicEpley.estimate(80.0, 1.0))
    }

    @Test fun weightDependentEpleyInverts() {
        val e = WeightDependentEpley.estimate(100.0, 8.0)
        assertTrue(e > 100.0)
        assertTrue(abs(WeightDependentEpley.loadFor(e, 8.0) - 100.0) < 0.01)
    }

    @Test fun macroGoalsSplitCalories() {
        // 30 / 40 / 30 split of 2000 kcal, rounded half up.
        assertEquals(MacroGoals(150, 200, 67), MacroGoals.resolve(2000.0, 0, 0, 0))
        assertEquals(MacroGoals(0, 0, 0), MacroGoals.resolve(null, 0, 0, 0))
    }
}

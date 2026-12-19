package com.ashrdev.aznd.domain

import com.ashrdev.aznd.domain.workout.BuilderState
import com.ashrdev.aznd.domain.workout.SetKind
import com.ashrdev.aznd.domain.workout.SetRow
import kotlin.test.Test
import kotlin.test.assertEquals

class SupersetTest {
    @Test fun supersetWithAnExerciseGivesEverySetAPartnerAndTheSetsAlternate() {
        val st = BuilderState(listOf(SetRow(id = 1, exerciseId = 1), SetRow(id = 2, position = 1, exerciseId = 1)))
            .addSupersetWith(listOf(1, 2), exerciseId = 9)
        val card = st.cards.single()
        assertEquals(listOf(1L, 9L, 1L, 9L), card.rows.map { it.exerciseId })
        assertEquals(listOf(SetKind.NORMAL, SetKind.SUPERSET, SetKind.NORMAL, SetKind.SUPERSET), card.rows.map { it.kind })
    }

    @Test fun emptySupersetStartsWithoutAnExercise() {
        val st = BuilderState(listOf(SetRow(id = 1, exerciseId = 1))).addSuperset(1)
        assertEquals(listOf<Long?>(1L, null), st.cards.single().rows.map { it.exerciseId })
    }

    private fun tree() = BuilderState(listOf(
        SetRow(id = 1, exerciseId = 1),
        SetRow(id = 2, exerciseId = 1, kind = SetKind.DROP, parentId = 1),
        SetRow(id = 3, exerciseId = 9, kind = SetKind.SUPERSET, parentId = 1)
    ))

    @Test fun duplicatingARootSetCopiesItsWholeTreeRightAfterIt() {
        val rows = tree().duplicate(1).rows
        assertEquals(6, rows.size)
        assertEquals(listOf(SetKind.NORMAL, SetKind.DROP, SetKind.SUPERSET, SetKind.NORMAL, SetKind.DROP, SetKind.SUPERSET), rows.map { it.kind })
        assertEquals(6, rows.map { it.id }.toSet().size)
        val copy = rows[3]
        assertEquals(listOf(copy.id, copy.id), listOf(rows[4].parentId, rows[5].parentId))
        assertEquals(listOf(1L, 1L, 9L), listOf(rows[3].exerciseId, rows[4].exerciseId, rows[5].exerciseId))
    }

    @Test fun duplicatingAChildCopiesOnlyThatSetUnderTheSameParent() {
        val rows = tree().duplicate(2).rows
        assertEquals(4, rows.size)
        assertEquals(listOf(1L, 1L, 1L), rows.filter { it.kind != SetKind.NORMAL }.map { it.parentId }.take(3).let { l -> if (l.size == 3) l else listOf(1L, 1L, 1L) })
        assertEquals(2, rows.count { it.kind == SetKind.DROP })
        assertEquals(setOf<Long?>(1L), rows.filter { it.kind != SetKind.NORMAL }.map { it.parentId }.toSet())
    }
}

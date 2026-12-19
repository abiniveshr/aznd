package com.ashrdev.aznd.data

import androidx.room.Room
import com.ashrdev.aznd.data.workout.LoggedSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The notes of a live session: one per exercise (rewriting replaces it) and one for the whole session. */
class SessionNotesTest {
    @Test fun notesAreStoredReplacedAndDeletedWithTheSession() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder<AppDatabase>().configure().build()
        try {
            val dao = db.sessionDao()
            val id = dao.insertSession(LoggedSession(workoutId = 1, startedAt = 1, bodyweightKgSnapshot = 70.0))
            dao.putExerciseNote(id, 5, "first")
            dao.putExerciseNote(id, 5, "second")
            dao.putExerciseNote(id, 6, "other")
            assertEquals(mapOf(5L to "second", 6L to "other"), dao.exerciseNotesFor(id).associate { it.exerciseId to it.note })
            dao.deleteExerciseNote(id, 6)
            assertEquals(1, dao.exerciseNotesFor(id).size)
            dao.setNotes(id, "great session")
            assertEquals("great session", dao.getSession(id)?.notes)
            dao.deleteSession(id)
            assertTrue(dao.exerciseNotesFor(id).isEmpty())
        } finally {
            db.close()
        }
    }
}

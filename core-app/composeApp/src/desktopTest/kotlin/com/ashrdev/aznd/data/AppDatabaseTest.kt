package com.ashrdev.aznd.data

import androidx.room.Room
import androidx.room.useWriterConnection
import androidx.room.execSQL
import com.ashrdev.aznd.data.nutrition.ASHWAGANDHA_SUPPLEMENT_ID
import com.ashrdev.aznd.data.nutrition.CREATINE_SUPPLEMENT_ID
import com.ashrdev.aznd.data.streaks.StreakEntity
import com.ashrdev.aznd.domain.workout.Muscle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The shared database on the desktop JVM with bundled SQLite (the same driver the phone uses). */
class AppDatabaseTest {
    @Test fun freshDatabaseIsSeededAndDaosWork() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder<AppDatabase>().configure().build()
        try {
            // onCreate inserts the built-in supplements
            val ids = db.supplementDao().observeAll().first().map { it.id }.toSet()
            assertEquals(setOf(CREATINE_SUPPLEMENT_ID, ASHWAGANDHA_SUPPLEMENT_ID), ids)
            // a DAO round trip
            val id = db.streakDao().insertStreak(StreakEntity(name = "Test", startDate = "2026-01-01"))
            assertEquals("Test", db.streakDao().getStreak(id)?.name)
            assertEquals(1, db.streakDao().streakCount())
        } finally {
            db.close()
        }
    }

    @Test fun reopeningRepairsUnknownMuscles() = runBlocking {
        val file = File.createTempFile("aznd", ".db").apply { delete(); deleteOnExit() }
        val first = Room.databaseBuilder<AppDatabase>(file.absolutePath).configure().build()
        first.useWriterConnection { c ->
            c.execSQL(
                "INSERT INTO catalog_exercise (name, type, primaryMuscle, secondaryMuscles, bodyweightShare, isCustom) " +
                    "VALUES ('Old press', 'WEIGHTED', 'SHOULDERS', 'SHOULDERS,TRICEPS', 0.0, 1), " +
                    "('Odd row', 'WEIGHTED', 'NOT_A_MUSCLE', '', 0.0, 1)"
            )
        }
        first.close()
        // onOpen runs before the first query of the reopened database
        val db = Room.databaseBuilder<AppDatabase>(file.absolutePath).configure().build()
        try {
            val press = assertNotNull(db.exerciseDao().findByName("Old press"))
            assertEquals(Muscle.SIDE_DELTS, press.primaryMuscle)
            assertEquals(Muscle.CHEST, assertNotNull(db.exerciseDao().findByName("Odd row")).primaryMuscle)
        } finally {
            db.close()
            file.delete()
        }
    }
}

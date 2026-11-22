package com.ashrdev.aznd.data.workout

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds the warm-up / top-set flag to template and session rows, and the logger's "done" tick to
 * session rows. Rows that already hold reps or seconds count as done, so a session that was running
 * during the update resumes with its logged sets collapsed (finished sessions get the same, for
 * consistency).
 */
val MIGRATION_23_24 = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `template_set` ADD COLUMN `tag` TEXT")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `tag` TEXT")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `done` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `session_set` SET `done` = 1 WHERE `reps` > 0 OR `durationSec` > 0")
    }
}

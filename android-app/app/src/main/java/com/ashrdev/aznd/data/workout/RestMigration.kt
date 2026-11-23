package com.ashrdev.aznd.data.workout

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds the per-set rest time (null = default rest, 0 = deleted) to session rows. */
val MIGRATION_25_26 = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `restSec` INTEGER")
    }
}

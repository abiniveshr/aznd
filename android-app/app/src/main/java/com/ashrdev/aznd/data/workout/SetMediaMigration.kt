package com.ashrdev.aznd.data.workout

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds the per-set photos / videos (set_media). The workout's own media stays in logged_session.photoUri. */
val MIGRATION_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `set_media` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`sessionId` INTEGER NOT NULL, `setId` INTEGER NOT NULL, `uri` TEXT NOT NULL, " +
                "`isVideo` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`sessionId`) REFERENCES `logged_session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_set_media_sessionId` ON `set_media` (`sessionId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_set_media_setId` ON `set_media` (`setId`)")
    }
}

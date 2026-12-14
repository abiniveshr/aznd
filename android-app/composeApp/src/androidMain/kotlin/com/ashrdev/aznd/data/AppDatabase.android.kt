package com.ashrdev.aznd.data

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.room.Room
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.ashrdev.aznd.platform.settingsFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Volatile private var instance: AppDatabase? = null
private val instanceLock = Any()

/**
 * Tests only: the SQLite driver [getInstance] uses instead of bundled SQLite (JVM unit tests cannot load its
 * native library). Null in the app.
 */
@VisibleForTesting
internal var testSqliteDriver: SQLiteDriver? = null

/**
 * The app's database (one per process): aznd.db in the app's databases folder, bundled SQLite. The first call also
 * starts the start-up seeding in the background.
 */
fun AppDatabase.Companion.getInstance(context: Context): AppDatabase {
    return instance ?: synchronized(instanceLock) {
        instance ?: Room.databaseBuilder<AppDatabase>(context.applicationContext, AppDatabase.FILE_NAME)
            .configure(testSqliteDriver ?: BundledSQLiteDriver())
            .build()
            .also { db ->
                instance = db
                val settings = context.applicationContext.settingsFactory
                CoroutineScope(Dispatchers.IO).launch {
                    // First-run seeding must never crash the app; the catalog is retried on every start.
                    seedAppDatabase(db, settings) { message, error ->
                        if (error == null) Log.w("AppDatabase", message) else Log.e("AppDatabase", message, error)
                    }
                }
            }
    }
}

package com.ashrdev.aznd.data.nutrition

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import kotlinx.coroutines.flow.Flow

/**
 * One nutrient amount of a logged entry (any unit of the nutrient's catalog unit). [source] is the
 * name of a [NutrientSource]. Supplement doses also carry one row with nutrientId "supp:<supplementId>"
 * whose amount is the dose taken (see [SupplementIds]).
 */
@Entity(
    tableName = "food_entry_nutrient",
    primaryKeys = ["entryId", "nutrientId", "source"],
    foreignKeys = [ForeignKey(
        entity = FoodEntry::class,
        parentColumns = ["id"],
        childColumns = ["entryId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("entryId")]
)
data class FoodEntryNutrient(
    val entryId: Long,
    val nutrientId: String,
    val amount: Double,
    val source: String = NutrientSource.FOOD.name
)

/** A [FoodEntryNutrient] joined with its entry's time, so rows can be grouped by day. */
data class FoodNutrientRow(
    val entryId: Long,
    val eatenAt: Long,
    val nutrientId: String,
    val amount: Double,
    val source: String
)

/** A custom ingredient's amount of one nutrient per 100 g. Only nutrients the user filled in exist. */
@Entity(
    tableName = "ingredient_nutrient",
    primaryKeys = ["ingredientId", "nutrientId"],
    foreignKeys = [ForeignKey(
        entity = Ingredient::class,
        parentColumns = ["id"],
        childColumns = ["ingredientId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class IngredientNutrient(
    val ingredientId: Long,
    val nutrientId: String,
    val amountPer100: Double
)

/**
 * A supplement product. [unit] is the dose unit ("g", "mg", "capsules"...), [doseAmount] one dose in
 * that unit, [targetPerDay] an optional daily target in the same unit. Creatine and ashwagandha are
 * built in ([builtIn]).
 */
@Entity(tableName = "supplement")
data class Supplement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: String,
    val doseAmount: Double,
    val targetPerDay: Double? = null,
    val builtIn: Boolean = false
)

/** Vitamin / mineral content of one dose of a supplement. */
@Entity(
    tableName = "supplement_nutrient",
    primaryKeys = ["supplementId", "nutrientId"],
    foreignKeys = [ForeignKey(
        entity = Supplement::class,
        parentColumns = ["id"],
        childColumns = ["supplementId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class SupplementNutrient(
    val supplementId: Long,
    val nutrientId: String,
    val amountPerDose: Double
)

@Dao
interface SupplementDao {
    /** Built-ins first, then A to Z. */
    @Query("SELECT * FROM supplement ORDER BY builtIn DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<Supplement>>

    @Query("SELECT * FROM supplement_nutrient")
    fun observeAllNutrients(): Flow<List<SupplementNutrient>>

    @Query("SELECT * FROM supplement WHERE id = :id")
    suspend fun get(id: Long): Supplement?

    @Query("SELECT * FROM supplement_nutrient WHERE supplementId = :id")
    suspend fun nutrientsOf(id: Long): List<SupplementNutrient>

    @Insert
    suspend fun insert(supplement: Supplement): Long

    @Update
    suspend fun update(supplement: Supplement)

    @Insert
    suspend fun insertNutrients(rows: List<SupplementNutrient>)

    @Query("DELETE FROM supplement_nutrient WHERE supplementId = :id")
    suspend fun clearNutrients(id: Long)

    @Query("DELETE FROM supplement WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertEntry(entry: FoodEntry): Long

    @Insert
    suspend fun insertEntryNutrients(rows: List<FoodEntryNutrient>)

    /** Adds ([supplement].id == 0) or updates a supplement with its per-dose nutrients; returns its id. */
    @Transaction
    suspend fun save(supplement: Supplement, nutrients: Map<String, Double>): Long {
        val id = if (supplement.id == 0L) insert(supplement) else {
            update(supplement)
            supplement.id
        }
        clearNutrients(id)
        val rows = nutrients.filterValues { it > 0.0 }.map { SupplementNutrient(id, it.key, it.value) }
        if (rows.isNotEmpty()) insertNutrients(rows)
        return id
    }

    /**
     * Logs [servings] doses of a supplement at [atMs] as a 0 kcal food entry: one "supp:<id>" row
     * with the dose taken, plus a SUPPLEMENT row per nutrient the product contains. Returns the new
     * entry id, or null when the supplement no longer exists.
     */
    @Transaction
    suspend fun logDose(supplementId: Long, atMs: Long, servings: Double): Long? {
        val s = get(supplementId) ?: return null
        val entryId = insertEntry(FoodEntry(eatenAt = atMs, name = s.name, calories = 0.0, proteinG = 0.0, carbsG = 0.0, fatG = 0.0))
        val supp = NutrientSource.SUPPLEMENT.name
        val rows = ArrayList<FoodEntryNutrient>()
        rows += FoodEntryNutrient(entryId, SupplementIds.nutrientId(s.id), s.doseAmount * servings, supp)
        for (n in nutrientsOf(s.id)) rows += FoodEntryNutrient(entryId, n.nutrientId, n.amountPerDose * servings, supp)
        insertEntryNutrients(rows)
        return entryId
    }
}

/** Fixed ids of the built-in supplements. */
const val CREATINE_SUPPLEMENT_ID = 1L
const val ASHWAGANDHA_SUPPLEMENT_ID = 2L

/** Inserts (or keeps) the built-in supplements; used by the 26 -> 27 migration and on fresh installs. */
val BUILT_IN_SUPPLEMENT_SQL = listOf(
    "INSERT OR IGNORE INTO `supplement` (`id`, `name`, `unit`, `doseAmount`, `targetPerDay`, `builtIn`) " +
        "VALUES ($CREATINE_SUPPLEMENT_ID, 'Creatine', 'g', 5.0, 5.0, 1)",
    "INSERT OR IGNORE INTO `supplement` (`id`, `name`, `unit`, `doseAmount`, `targetPerDay`, `builtIn`) " +
        "VALUES ($ASHWAGANDHA_SUPPLEMENT_ID, 'Ashwagandha', 'mg', 300.0, NULL, 1)"
)

/** The built-in supplements as first installed; "Delete" in Manage data resets them to these. */
val BUILT_IN_SUPPLEMENTS = listOf(
    Supplement(id = CREATINE_SUPPLEMENT_ID, name = "Creatine", unit = "g", doseAmount = 5.0, targetPerDay = 5.0, builtIn = true),
    Supplement(id = ASHWAGANDHA_SUPPLEMENT_ID, name = "Ashwagandha", unit = "mg", doseAmount = 300.0, targetPerDay = null, builtIn = true)
)

fun seedBuiltInSupplements(db: SupportSQLiteDatabase) {
    BUILT_IN_SUPPLEMENT_SQL.forEach { db.execSQL(it) }
}

/**
 * Version 26 -> 27: per-entry nutrient amounts, per-ingredient nutrients and serving size,
 * supplements (with the built-in creatine and ashwagandha). Keeps every existing row.
 */
val MIGRATION_26_27 = object : Migration(26, 27) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `food_entry_nutrient` (`entryId` INTEGER NOT NULL, `nutrientId` TEXT NOT NULL, " +
                "`amount` REAL NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`entryId`, `nutrientId`, `source`), " +
                "FOREIGN KEY(`entryId`) REFERENCES `food_entry`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_food_entry_nutrient_entryId` ON `food_entry_nutrient` (`entryId`)")
        db.execSQL("ALTER TABLE `ingredient` ADD COLUMN `servingG` REAL")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ingredient_nutrient` (`ingredientId` INTEGER NOT NULL, `nutrientId` TEXT NOT NULL, " +
                "`amountPer100` REAL NOT NULL, PRIMARY KEY(`ingredientId`, `nutrientId`), " +
                "FOREIGN KEY(`ingredientId`) REFERENCES `ingredient`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `supplement` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `unit` TEXT NOT NULL, `doseAmount` REAL NOT NULL, `targetPerDay` REAL, " +
                "`builtIn` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `supplement_nutrient` (`supplementId` INTEGER NOT NULL, `nutrientId` TEXT NOT NULL, " +
                "`amountPerDose` REAL NOT NULL, PRIMARY KEY(`supplementId`, `nutrientId`), " +
                "FOREIGN KEY(`supplementId`) REFERENCES `supplement`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        seedBuiltInSupplements(db)
    }
}

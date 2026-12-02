package com.ashrdev.aznd.data.nutrition

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Transaction
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ashrdev.aznd.domain.nutrition.CalorieGoal
import com.ashrdev.aznd.domain.nutrition.CalorieTarget
import com.ashrdev.aznd.domain.nutrition.LifeStage
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientTargets
import com.ashrdev.aznd.domain.nutrition.NutritionProfile
import com.ashrdev.aznd.domain.nutrition.Sex
import kotlinx.coroutines.flow.Flow

/** One thing eaten. [eatenAt] is epoch millis; calories in kcal, macros in grams. */
@Entity(tableName = "food_entry", indices = [Index("eatenAt")])
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eatenAt: Long,
    val name: String,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double
)

@Dao
interface FoodDao {
    @Insert
    suspend fun insert(entry: FoodEntry): Long

    @Insert
    suspend fun insertNutrients(rows: List<FoodEntryNutrient>)

    /** Saves a meal and its nutrient amounts together; returns the new entry id. */
    @Transaction
    suspend fun insertWithNutrients(entry: FoodEntry, nutrients: List<FoodEntryNutrient>): Long {
        val id = insert(entry)
        if (nutrients.isNotEmpty()) insertNutrients(nutrients.map { it.copy(entryId = id) })
        return id
    }

    @Query("SELECT * FROM food_entry ORDER BY eatenAt DESC, id DESC")
    fun observeAll(): Flow<List<FoodEntry>>

    /** Every logged nutrient amount with the time of its entry, oldest first. */
    @Query(
        "SELECT n.entryId AS entryId, e.eatenAt AS eatenAt, n.nutrientId AS nutrientId, n.amount AS amount, " +
            "n.source AS source FROM food_entry_nutrient n INNER JOIN food_entry e ON e.id = n.entryId " +
            "ORDER BY e.eatenAt, n.entryId"
    )
    fun observeNutrientRows(): Flow<List<FoodNutrientRow>>

    /** Nutrient amounts of the entries eaten in [from, to), for one day or a range. */
    @Query(
        "SELECT n.entryId AS entryId, e.eatenAt AS eatenAt, n.nutrientId AS nutrientId, n.amount AS amount, " +
            "n.source AS source FROM food_entry_nutrient n INNER JOIN food_entry e ON e.id = n.entryId " +
            "WHERE e.eatenAt >= :from AND e.eatenAt < :to ORDER BY e.eatenAt, n.entryId"
    )
    fun observeNutrientRowsBetween(from: Long, to: Long): Flow<List<FoodNutrientRow>>

    @Query("DELETE FROM food_entry WHERE id = :id")
    suspend fun delete(id: Long)
}

/** Version 14 -> 15: adds the food log, keeps every existing row. */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `food_entry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`eatenAt` INTEGER NOT NULL, `name` TEXT NOT NULL, `calories` REAL NOT NULL, " +
                "`proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL, `fatG` REAL NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_food_entry_eatenAt` ON `food_entry` (`eatenAt`)")
    }
}

class NutritionTargetsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("macro_targets", Context.MODE_PRIVATE)

    var goal: CalorieGoal by mutableStateOf(
        runCatching { CalorieGoal.valueOf(prefs.getString("goal", null) ?: "") }.getOrDefault(CalorieGoal.MAINTAIN)
    )
        private set
    var advancedOffset: Int by mutableIntStateOf(prefs.getInt("advanced_offset", 0))
        private set
    var proteinG: Int by mutableIntStateOf(prefs.getInt("protein", 0))
        private set
    var carbsG: Int by mutableIntStateOf(prefs.getInt("carbs", 0))
        private set
    var fatG: Int by mutableIntStateOf(prefs.getInt("fat", 0))
        private set

    /** Body fat % the goal aims for (null = not set). Used to estimate a goal bodyweight. */
    var goalBodyFat: Double? by mutableStateOf(
        prefs.getFloat("goal_body_fat", -1f).takeIf { it > 0f }?.toDouble()
    )
        private set

    fun saveGoalBodyFat(percent: Double?) {
        goalBodyFat = percent
        prefs.edit().apply {
            if (percent == null) remove("goal_body_fat") else putFloat("goal_body_fat", percent.toFloat())
        }.apply()
    }

    fun save(goal: CalorieGoal, advancedOffset: Int, proteinG: Int, carbsG: Int, fatG: Int) {
        this.goal = goal
        this.advancedOffset = advancedOffset.coerceIn(-CalorieTarget.MAX_ADVANCED_OFFSET, CalorieTarget.MAX_ADVANCED_OFFSET)
        this.proteinG = proteinG.coerceAtLeast(0)
        this.carbsG = carbsG.coerceAtLeast(0)
        this.fatG = fatG.coerceAtLeast(0)
        prefs.edit()
            .putString("goal", this.goal.name).putInt("advanced_offset", this.advancedOffset)
            .putInt("protein", this.proteinG).putInt("carbs", this.carbsG).putInt("fat", this.fatG)
            .apply()
    }

    // ---- Micronutrient profile, target overrides and pins (same preferences file as the macro goals) ----

    /** Sex, birth year and diet the default nutrient targets are worked out from. */
    var profile: NutritionProfile by mutableStateOf(
        NutritionProfile(
            sex = runCatching { Sex.valueOf(prefs.getString("profile_sex", null) ?: "") }.getOrNull(),
            birthYear = prefs.getInt("profile_birth_year", 0).takeIf { it > 0 },
            vegetarian = prefs.getBoolean("profile_vegetarian", false),
            lifeStage = runCatching { LifeStage.valueOf(prefs.getString("profile_life_stage", null) ?: "") }
                .getOrDefault(LifeStage.NONE)
        )
    )
        private set

    fun saveProfile(profile: NutritionProfile) {
        this.profile = profile
        prefs.edit().apply {
            if (profile.sex == null) remove("profile_sex") else putString("profile_sex", profile.sex.name)
            if (profile.birthYear == null) remove("profile_birth_year") else putInt("profile_birth_year", profile.birthYear)
            putBoolean("profile_vegetarian", profile.vegetarian)
            putString("profile_life_stage", profile.lifeStage.name)
        }.apply()
    }

    /** Nutrient id -> the target the user typed in place of the default. */
    var targetOverrides: Map<String, Double> by mutableStateOf(parseOverrides(prefs.getString("nutrient_targets", null)))
        private set

    /** Sets (or, with null, clears) one nutrient's own target. */
    fun setTargetOverride(nutrientId: String, value: Double?) {
        saveOverrides(
            if (value == null) targetOverrides - nutrientId else targetOverrides + (nutrientId to value.coerceAtLeast(0.0))
        )
    }

    /** Replaces every override at once (used by import and "reset all"). */
    fun saveOverrides(overrides: Map<String, Double>) {
        targetOverrides = overrides
        prefs.edit().putString("nutrient_targets", overrides.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
    }

    /** The target in use: the user's override, else the default for the profile (null = no target). */
    fun effectiveTarget(nutrientId: String): Double? {
        targetOverrides[nutrientId]?.let { return it }
        val n = NutrientCatalog.byId(nutrientId) ?: return null
        return NutrientTargets.defaultTarget(n, profile)
    }

    /** The upper limit for the profile (null = none set). Not user-editable. */
    fun effectiveUpperLimit(nutrientId: String): Double? {
        val n = NutrientCatalog.byId(nutrientId) ?: return null
        return NutrientTargets.upperLimit(n, profile)
    }

    /** Nutrients shown first in the Micros list and charted by default, in order. */
    var pinnedNutrientIds: List<String> by mutableStateOf(
        if (prefs.contains("pinned_nutrients")) {
            prefs.getString("pinned_nutrients", "").orEmpty().split(',').filter { it.isNotBlank() }
        } else {
            NutrientCatalog.defaultPinnedIds
        }
    )
        private set

    fun savePinned(ids: List<String>) {
        pinnedNutrientIds = ids.distinct()
        prefs.edit().putString("pinned_nutrients", pinnedNutrientIds.joinToString(",")).apply()
    }

    fun setPinned(nutrientId: String, pinned: Boolean) {
        savePinned(if (pinned) pinnedNutrientIds + nutrientId else pinnedNutrientIds - nutrientId)
    }

    /**
     * Which collapsible sections of the Log page the user opened or closed, by section key. Sections
     * the user never touched are absent and use their own default (see [isSectionExpanded]).
     */
    var logSectionStates: Map<String, Boolean> by mutableStateOf(parseSectionStates(prefs.getStringSet("log_sections", null)))
        private set

    /** Whether section [key] is open: the user's choice, else [default]. */
    fun isSectionExpanded(key: String, default: Boolean): Boolean = logSectionStates[key] ?: default

    fun setSectionExpanded(key: String, expanded: Boolean) {
        logSectionStates = logSectionStates + (key to expanded)
        prefs.edit().putStringSet("log_sections", logSectionStates.map { "${it.key}=${if (it.value) 1 else 0}" }.toSet()).apply()
    }

    private fun parseSectionStates(raw: Set<String>?): Map<String, Boolean> =
        raw.orEmpty().mapNotNull { s ->
            val i = s.lastIndexOf('=')
            if (i <= 0) null else s.substring(0, i) to (s.substring(i + 1) == "1")
        }.toMap()

    private fun parseOverrides(raw: String?): Map<String, Double> =
        raw.orEmpty().split(',').mapNotNull { part ->
            val i = part.indexOf(':')
            if (i <= 0) return@mapNotNull null
            val v = part.substring(i + 1).toDoubleOrNull() ?: return@mapNotNull null
            part.substring(0, i) to v
        }.toMap()
}

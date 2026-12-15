package com.ashrdev.aznd.data.manage

import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.body.BodyMeasurement
import com.ashrdev.aznd.data.body.BodyWeightEntry
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.data.nutrition.FoodEntryNutrient
import com.ashrdev.aznd.data.nutrition.Ingredient
import com.ashrdev.aznd.data.nutrition.IngredientNutrient
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.nutrition.BUILT_IN_SUPPLEMENTS
import com.ashrdev.aznd.data.nutrition.Supplement
import com.ashrdev.aznd.data.nutrition.SupplementNutrient
import com.ashrdev.aznd.domain.nutrition.CalorieGoal
import com.ashrdev.aznd.domain.nutrition.LifeStage
import com.ashrdev.aznd.domain.nutrition.NutrientCatalog
import com.ashrdev.aznd.domain.nutrition.NutrientSource
import com.ashrdev.aznd.domain.nutrition.NutritionProfile
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.domain.nutrition.SupplementIds
import com.ashrdev.aznd.ui.common.DayRange
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject

class BodyweightModule(private val db: AppDatabase) : DataModule {
    override val id = "bodyweight"
    override val app = DataApp.BODY
    override val title = "Bodyweight log"
    override val description = "Every bodyweight reading you logged"
    override val unit = "readings"
    override val supportsDateRange = true
    override val dateRangeNote = "by the day it was measured"
    override val canExport = true
    override val canImport = true

    private val dao get() = db.manageDao()

    override suspend fun count(range: DayRange): Int = dao.countWeights(range.fromMillis, range.toMillisExclusive)

    override suspend fun delete(range: DayRange) = dao.deleteWeights(range.fromMillis, range.toMillisExclusive)

    override suspend fun export(range: DayRange): ModuleExport {
        val list = dao.weights(range.fromMillis, range.toMillisExclusive)
        return ModuleExport(
            list.size,
            JSONObject().put(
                "weights",
                list.toJsonArray { JSONObject().put("measuredAt", it.measuredAt).put("weightKg", it.weightKg) }
            )
        )
    }

    override suspend fun import(data: JSONObject, version: Int): ImportOutcome {
        var added = 0
        var skipped = 0
        for (w in data.arrayOrEmpty("weights").mapObjects { it }) {
            val at = w.getLong("measuredAt")
            val kg = w.getDouble("weightKg")
            if (dao.weightExists(at, kg) > 0) {
                skipped++
            } else {
                db.bodyDao().insertWeight(BodyWeightEntry(measuredAt = at, weightKg = kg))
                added++
            }
        }
        return ImportOutcome(added, skipped)
    }
}

class BodyMeasurementsModule(private val db: AppDatabase, private val bodyFat: Boolean) : DataModule {
    override val id = if (bodyFat) "body_fat" else "body_measurements"
    override val app = DataApp.BODY
    override val title = if (bodyFat) "Body fat log" else "Body measurements"
    override val description = if (bodyFat) "Every body fat % reading you logged" else "Height and tape measurements (chest, waist, arms, legs and so on)"
    override val unit = "readings"
    override val supportsDateRange = true
    override val dateRangeNote = "by the day it was measured"
    override val canExport = true
    override val canImport = true

    private val dao get() = db.manageDao()

    override suspend fun count(range: DayRange): Int =
        dao.countMeasurements(bodyFat, range.fromMillis, range.toMillisExclusive)

    override suspend fun delete(range: DayRange) =
        dao.deleteMeasurements(bodyFat, range.fromMillis, range.toMillisExclusive)

    override suspend fun export(range: DayRange): ModuleExport {
        val list = dao.measurements(bodyFat, range.fromMillis, range.toMillisExclusive)
        return ModuleExport(
            list.size,
            JSONObject().put(
                "measurements",
                list.toJsonArray {
                    JSONObject().put("site", it.site).put("measuredAt", it.measuredAt).put("value", it.valueCm)
                }
            )
        )
    }

    override suspend fun import(data: JSONObject, version: Int): ImportOutcome {
        var added = 0
        var skipped = 0
        for (m in data.arrayOrEmpty("measurements").mapObjects { it }) {
            val site = m.getString("site")
            val isFat = site == "BODY_FAT"
            if (isFat != bodyFat) {
                skipped++
                continue
            }
            val at = m.getLong("measuredAt")
            val value = m.getDouble("value")
            if (dao.measurementExists(site, at, value) > 0) {
                skipped++
            } else {
                db.bodyDao().insertMeasurement(BodyMeasurement(site = site, measuredAt = at, valueCm = value))
                added++
            }
        }
        return ImportOutcome(added, skipped)
    }
}

class FoodLogModule(private val db: AppDatabase) : DataModule {
    override val id = "food_log"
    override val app = DataApp.NUTRITION
    override val title = "Food log"
    override val description = "Everything you logged as eaten, with calories, macros, micronutrients and supplement doses"
    override val unit = "entries"
    override val payloadVersion = 2
    override val supportsDateRange = true
    override val dateRangeNote = "by the day it was eaten"
    override val canExport = true
    override val canImport = true

    private val dao get() = db.manageDao()

    override suspend fun count(range: DayRange): Int = dao.countFood(range.fromMillis, range.toMillisExclusive)

    override suspend fun delete(range: DayRange) = dao.deleteFood(range.fromMillis, range.toMillisExclusive)

    override suspend fun export(range: DayRange): ModuleExport {
        val list = dao.foodEntries(range.fromMillis, range.toMillisExclusive)
        val nutrients = dao.foodNutrients(range.fromMillis, range.toMillisExclusive).groupBy { it.entryId }
        val supplementNames = dao.allSupplements().associate { it.id to it.name }
        return ModuleExport(
            list.size,
            JSONObject().put(
                "entries",
                list.toJsonArray { e ->
                    JSONObject()
                        .put("eatenAt", e.eatenAt)
                        .put("name", e.name)
                        .put("calories", e.calories)
                        .put("proteinG", e.proteinG)
                        .put("carbsG", e.carbsG)
                        .put("fatG", e.fatG)
                        .put(
                            "nutrients",
                            nutrients[e.id].orEmpty().toJsonArray { n ->
                                JSONObject()
                                    .put("nutrientId", n.nutrientId)
                                    .put("amount", n.amount)
                                    .put("source", n.source)
                                    // A dose row points at a supplement id that differs between phones, so keep its name too.
                                    .also { o -> SupplementIds.idOf(n.nutrientId)?.let { id -> supplementNames[id]?.let { o.put("supplement", it) } } }
                            }
                        )
                }
            )
        )
    }

    override suspend fun import(data: JSONObject, version: Int): ImportOutcome {
        var added = 0
        var skipped = 0
        for (e in data.arrayOrEmpty("entries").mapObjects { it }) {
            val at = e.getLong("eatenAt")
            val name = e.getString("name")
            val calories = e.getDouble("calories")
            if (dao.foodExists(at, name, calories) > 0) {
                skipped++
            } else {
                val rows = ArrayList<FoodEntryNutrient>()
                for (n in e.arrayOrEmpty("nutrients").mapObjects { it }) {
                    var nutrientId = n.getString("nutrientId")
                    if (SupplementIds.isSupplementId(nutrientId)) {
                        val byName = n.stringOrNull("supplement")?.let { dao.supplementIdByName(it) }
                        if (byName != null) nutrientId = SupplementIds.nutrientId(byName)
                    } else if (NutrientCatalog.byId(nutrientId) == null) {
                        continue
                    }
                    rows += FoodEntryNutrient(
                        0, nutrientId, n.getDouble("amount"), NutrientSource.fromName(n.stringOrNull("source")).name
                    )
                }
                db.foodDao().insertWithNutrients(
                    FoodEntry(
                        eatenAt = at,
                        name = name,
                        calories = calories,
                        proteinG = e.optDouble("proteinG", 0.0),
                        carbsG = e.optDouble("carbsG", 0.0),
                        fatG = e.optDouble("fatG", 0.0)
                    ),
                    rows.distinctBy { it.nutrientId to it.source }
                )
                added++
            }
        }
        return ImportOutcome(added, skipped)
    }
}

class CustomIngredientsModule(private val db: AppDatabase) : DataModule {
    override val id = "custom_ingredients"
    override val app = DataApp.NUTRITION
    override val title = "Custom ingredients"
    override val description = "Ingredients you added, with their calories, macros and micronutrients per 100 g"
    override val unit = "ingredients"
    override val payloadVersion = 2
    override val canExport = true
    override val canImport = true

    private val dao get() = db.manageDao()

    override suspend fun count(range: DayRange): Int = dao.countIngredients()

    override suspend fun delete(range: DayRange) = dao.deleteAllIngredients()

    override suspend fun export(range: DayRange): ModuleExport {
        val list = dao.ingredients()
        val nutrients = dao.ingredientNutrients().groupBy { it.ingredientId }
        return ModuleExport(
            list.size,
            JSONObject().put(
                "ingredients",
                list.toJsonArray { ing ->
                    JSONObject()
                        .put("name", ing.name)
                        .put("caloriesPer100", ing.caloriesPer100)
                        .put("proteinPer100", ing.proteinPer100)
                        .put("carbsPer100", ing.carbsPer100)
                        .put("fatPer100", ing.fatPer100)
                        .put("servingG", ing.servingG)
                        .put(
                            "nutrients",
                            nutrients[ing.id].orEmpty().toJsonArray {
                                JSONObject().put("nutrientId", it.nutrientId).put("amountPer100", it.amountPer100)
                            }
                        )
                }
            )
        )
    }

    override suspend fun import(data: JSONObject, version: Int): ImportOutcome {
        var added = 0
        var skipped = 0
        for (i in data.arrayOrEmpty("ingredients").mapObjects { it }) {
            val name = i.getString("name")
            if (dao.ingredientExists(name) > 0) {
                skipped++
            } else {
                val rows = i.arrayOrEmpty("nutrients").mapObjects { it }
                    .filter { NutrientCatalog.byId(it.getString("nutrientId")) != null }
                    .map { IngredientNutrient(0, it.getString("nutrientId"), it.getDouble("amountPer100")) }
                db.ingredientDao().insertWithNutrients(
                    Ingredient(
                        name = name,
                        caloriesPer100 = i.optDouble("caloriesPer100", 0.0),
                        proteinPer100 = i.optDouble("proteinPer100", 0.0),
                        carbsPer100 = i.optDouble("carbsPer100", 0.0),
                        fatPer100 = i.optDouble("fatPer100", 0.0),
                        servingG = i.doubleOrNull("servingG")
                    ),
                    rows.distinctBy { it.nutrientId }
                )
                added++
            }
        }
        return ImportOutcome(added, skipped)
    }
}

class MacroGoalsModule(private val store: NutritionTargetsStore) : DataModule {
    override val id = "macro_goals"
    override val app = DataApp.NUTRITION
    override val title = "Macro goals"
    override val description = "Your calorie goal, protein, carbs and fat targets and goal body fat"
    override val unit = "goal sets"
    override val deleteNote = "Resets the goal to Maintain with no targets."
    override val canExport = true
    override val canImport = true

    private fun isSet(): Boolean =
        store.goal != CalorieGoal.MAINTAIN || store.advancedOffset != 0 ||
            store.proteinG + store.carbsG + store.fatG > 0 || store.goalBodyFat != null

    override suspend fun count(range: DayRange): Int = if (isSet()) 1 else 0

    override suspend fun delete(range: DayRange) {
        store.save(CalorieGoal.MAINTAIN, 0, 0, 0, 0)
        store.saveGoalBodyFat(null)
    }

    override suspend fun export(range: DayRange): ModuleExport? {
        if (!isSet()) return ModuleExport(0, JSONObject())
        return ModuleExport(
            1,
            JSONObject()
                .put("goal", store.goal.name)
                .put("advancedOffset", store.advancedOffset)
                .put("proteinG", store.proteinG)
                .put("carbsG", store.carbsG)
                .put("fatG", store.fatG)
                .put("goalBodyFat", store.goalBodyFat)
        )
    }

    override suspend fun import(data: JSONObject, version: Int): ImportOutcome {
        val goalName = data.stringOrNull("goal") ?: return ImportOutcome(skipped = 1)
        val goal = enumOrNull<CalorieGoal>(goalName) ?: return ImportOutcome(skipped = 1)
        store.save(
            goal,
            data.optInt("advancedOffset"),
            data.optInt("proteinG"),
            data.optInt("carbsG"),
            data.optInt("fatG")
        )
        store.saveGoalBodyFat(data.doubleOrNull("goalBodyFat"))
        return ImportOutcome(added = 1)
    }
}

class SupplementsModule(private val db: AppDatabase) : DataModule {
    override val id = "supplements"
    override val app = DataApp.NUTRITION
    override val title = "Supplements"
    override val description = "Supplements you added and your changes to the built-in ones, with dose, daily target and what one dose contains"
    override val unit = "supplements"
    override val deleteNote = "Removes your supplements and resets the built-in creatine and ashwagandha to their defaults. Logged doses are part of the Food log."
    override val canExport = true
    override val canImport = true

    private val dao get() = db.manageDao()

    /** Custom supplements plus the built-in ones whose settings or contents differ from the defaults. */
    private suspend fun exported(): Pair<List<Supplement>, Map<Long, List<SupplementNutrient>>> {
        val nutrients = dao.allSupplementNutrients().groupBy { it.supplementId }
        val list = dao.allSupplements().filter { s ->
            val default = BUILT_IN_SUPPLEMENTS.firstOrNull { it.id == s.id }
            !s.builtIn || default == null || s != default || nutrients[s.id].orEmpty().isNotEmpty()
        }.sortedWith(compareByDescending<Supplement> { it.builtIn }.thenBy { it.name.lowercase() })
        return list to nutrients
    }

    override suspend fun count(range: DayRange): Int = exported().first.size

    override suspend fun delete(range: DayRange) {
        dao.deleteCustomSupplements()
        BUILT_IN_SUPPLEMENTS.forEach { db.supplementDao().save(it, emptyMap()) }
    }

    override suspend fun export(range: DayRange): ModuleExport {
        val (list, nutrients) = exported()
        return ModuleExport(
            list.size,
            JSONObject().put(
                "supplements",
                list.toJsonArray { s ->
                    JSONObject()
                        .put("builtInId", if (s.builtIn) s.id else null)
                        .put("name", s.name)
                        .put("unit", s.unit)
                        .put("doseAmount", s.doseAmount)
                        .put("targetPerDay", s.targetPerDay)
                        .put(
                            "nutrients",
                            nutrients[s.id].orEmpty().toJsonArray {
                                JSONObject().put("nutrientId", it.nutrientId).put("amountPerDose", it.amountPerDose)
                            }
                        )
                }
            )
        )
    }

    override suspend fun import(data: JSONObject, version: Int): ImportOutcome {
        var added = 0
        var skipped = 0
        for (s in data.arrayOrEmpty("supplements").mapObjects { it }) {
            val name = s.getString("name")
            // An edited built-in overwrites the built-in with the same id.
            val builtIn = s.longOrNull("builtInId")?.let { id -> BUILT_IN_SUPPLEMENTS.firstOrNull { it.id == id } }
            if (builtIn != null) {
                val rows = s.arrayOrEmpty("nutrients").mapObjects { it }
                    .filter { NutrientCatalog.byId(it.getString("nutrientId")) != null }
                    .associate { it.getString("nutrientId") to it.getDouble("amountPerDose") }
                db.supplementDao().save(
                    builtIn.copy(
                        name = name,
                        unit = s.optString("unit", builtIn.unit),
                        doseAmount = s.optDouble("doseAmount", builtIn.doseAmount),
                        targetPerDay = s.doubleOrNull("targetPerDay")
                    ),
                    rows
                )
                added++
            } else if (dao.supplementExists(name) > 0) {
                skipped++
            } else {
                val rows = s.arrayOrEmpty("nutrients").mapObjects { it }
                    .filter { NutrientCatalog.byId(it.getString("nutrientId")) != null }
                    .associate { it.getString("nutrientId") to it.getDouble("amountPerDose") }
                db.supplementDao().save(
                    Supplement(
                        name = name,
                        unit = s.optString("unit", "mg"),
                        doseAmount = s.optDouble("doseAmount", 1.0),
                        targetPerDay = s.doubleOrNull("targetPerDay")
                    ),
                    rows
                )
                added++
            }
        }
        return ImportOutcome(added, skipped)
    }
}

class NutritionTargetsModule(private val store: NutritionTargetsStore) : DataModule {
    override val id = "nutrition_targets"
    override val app = DataApp.NUTRITION
    override val title = "Nutrition profile and targets"
    override val description = "Sex, birth year, vegetarian setting, your own nutrient targets and pinned nutrients"
    override val unit = "profiles"
    override val deleteNote = "Resets the profile, your nutrient targets and the pinned nutrients."
    override val canExport = true
    override val canImport = true

    private fun isSet(): Boolean =
        store.profile != NutritionProfile() || store.targetOverrides.isNotEmpty() ||
            store.pinnedNutrientIds != NutrientCatalog.defaultPinnedIds

    override suspend fun count(range: DayRange): Int = if (isSet()) 1 else 0

    override suspend fun delete(range: DayRange) {
        store.saveProfile(NutritionProfile())
        store.saveOverrides(emptyMap())
        store.savePinned(NutrientCatalog.defaultPinnedIds)
    }

    override suspend fun export(range: DayRange): ModuleExport? {
        if (!isSet()) return ModuleExport(0, JSONObject())
        val p = store.profile
        val overrides = JSONObject()
        store.targetOverrides.forEach { (id, v) -> overrides.put(id, v) }
        return ModuleExport(
            1,
            JSONObject()
                .put("sex", p.sex?.name)
                .put("birthYear", p.birthYear)
                .put("vegetarian", p.vegetarian)
                .put("lifeStage", p.lifeStage.name)
                .put("targets", overrides)
                .put("pinned", JSONArray(store.pinnedNutrientIds))
        )
    }

    override suspend fun import(data: JSONObject, version: Int): ImportOutcome {
        store.saveProfile(
            NutritionProfile(
                sex = enumOrNull<Sex>(data.stringOrNull("sex")),
                birthYear = data.intOrNull("birthYear"),
                vegetarian = data.optBoolean("vegetarian"),
                lifeStage = enumOrNull<LifeStage>(data.stringOrNull("lifeStage")) ?: LifeStage.NONE
            )
        )
        val targets = data.optJSONObject("targets")
        val overrides = LinkedHashMap<String, Double>()
        if (targets != null) {
            for (key in targets.keys()) if (NutrientCatalog.byId(key) != null) overrides[key] = targets.getDouble(key)
        }
        store.saveOverrides(overrides)
        val pinned = data.optJSONArray("pinned")
        if (pinned != null) {
            store.savePinned(List(pinned.length()) { pinned.getString(it) }.filter { NutrientCatalog.byId(it) != null })
        }
        return ImportOutcome(added = 1)
    }
}

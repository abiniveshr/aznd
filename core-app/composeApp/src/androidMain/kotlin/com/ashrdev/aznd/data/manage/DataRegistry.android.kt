package com.ashrdev.aznd.data.manage

import android.content.Context
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.platform.androidAppServices

/** [DataRegistry.create] for an Android context. */
fun DataRegistry.Companion.create(
    context: Context,
    db: AppDatabase,
    training: TrainingRepository,
    nutritionTargets: NutritionTargetsStore
): DataRegistry = create(androidAppServices(context).files, db, training, nutritionTargets)

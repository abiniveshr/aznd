package com.ashrdev.aznd.domain.nutrition

import java.util.Calendar
import kotlin.math.roundToInt

/** The sex the DRI tables are read for. Null in the profile = not set (the higher value is used). */
enum class Sex { MALE, FEMALE }

/** Stored only: pregnancy / lactation targets are not wired into [NutrientTargets] yet. */
enum class LifeStage { NONE, PREGNANT, LACTATING }

/**
 * What the default nutrient targets are worked out from. [birthYear] is a plain year; age is the
 * current year minus it, which is plenty for the age bands in the DRI tables.
 */
data class NutritionProfile(
    val sex: Sex? = null,
    val birthYear: Int? = null,
    val vegetarian: Boolean = false,
    val lifeStage: LifeStage = LifeStage.NONE
) {
    fun age(currentYear: Int = NutrientTargets.currentYear()): Int? =
        birthYear?.let { (currentYear - it).coerceAtLeast(0) }
}

/** Default targets and upper limits for a profile. User overrides live in the targets store, not here. */
object NutrientTargets {

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    /**
     * The daily target for [n]: the adult 19-50 value for the profile's sex, adjusted by the age
     * rules when a birth year is set, and multiplied for vegetarians (iron x1.8, zinc x1.5). For
     * STAY_UNDER nutrients this is the ceiling. Unknown sex gives the higher of the two values.
     * Null for SHOW_ONLY nutrients and ones with no value.
     */
    fun defaultTarget(n: Nutrient, profile: NutritionProfile, currentYear: Int = currentYear()): Double? {
        if (n.kind == TargetKind.SHOW_ONLY) return null
        val age = profile.age(currentYear)
        fun forSex(sex: Sex): Double? {
            var v = if (sex == Sex.MALE) n.targetMale else n.targetFemale
            if (age != null) {
                for (rule in n.ageRules) {
                    if (rule.kind != AgeRuleKind.TARGET || !rule.matches(age)) continue
                    v = (if (sex == Sex.MALE) rule.male else rule.female) ?: v
                }
            }
            return v
        }
        val base = when (profile.sex) {
            Sex.MALE -> forSex(Sex.MALE)
            Sex.FEMALE -> forSex(Sex.FEMALE)
            null -> listOfNotNull(forSex(Sex.MALE), forSex(Sex.FEMALE)).maxOrNull()
        } ?: return null
        val scaled = if (profile.vegetarian) base * n.vegetarianMultiplier else base
        return if (scaled == base) base else (scaled * 10).roundToInt() / 10.0
    }

    /** The tolerable upper limit (sodium: the CDRR) with the age rules applied; null = none set. */
    fun upperLimit(n: Nutrient, profile: NutritionProfile, currentYear: Int = currentYear()): Double? {
        var v = n.ul ?: return null
        val age = profile.age(currentYear) ?: return v
        for (rule in n.ageRules) {
            if (rule.kind != AgeRuleKind.UL || !rule.matches(age)) continue
            v = rule.male ?: rule.female ?: v
        }
        return v
    }
}

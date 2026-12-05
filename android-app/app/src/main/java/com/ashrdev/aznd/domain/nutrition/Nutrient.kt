package com.ashrdev.aznd.domain.nutrition

/** Where a nutrient sits: Vitamins and Minerals are the Micros view, Other is the Other view. */
enum class NutrientGroup(val label: String) {
    VITAMIN("Vitamins"),
    MINERAL("Minerals"),
    OTHER("Other nutrients")
}

/**
 * What the default target means. REACH: eat at least this much. STAY_UNDER: the target is a ceiling
 * (nothing to "reach"). SHOW_ONLY: tracked and shown, no target.
 */
enum class TargetKind { REACH, STAY_UNDER, SHOW_ONLY }

/** Which logged amounts count toward a nutrient's upper limit: everything, or only supplement intake. */
enum class UlScope { ALL, SUPPLEMENT_ONLY }

/** Which value an [AgeRule] replaces. */
enum class AgeRuleKind { TARGET, UL }

/**
 * From [fromAge] up to and including [toAge] (null = no upper age), the target or UL becomes [male] /
 * [female] instead of the adult 19-50 value. A null value leaves that sex unchanged. Later rules win.
 * UL rules always carry the same value for both sexes.
 */
data class AgeRule(
    val kind: AgeRuleKind,
    val fromAge: Int,
    val toAge: Int? = null,
    val male: Double? = null,
    val female: Double? = null
) {
    fun matches(age: Int): Boolean = age >= fromAge && (toAge == null || age <= toAge)
}

/** The four info-screen texts of the detail sheet. */
data class NutrientInfo(
    val does: String,
    val low: String,
    val high: String,
    val sources: String
)

/**
 * One tracked nutrient. Targets are US/Canada DRI for adults 19-50 ([targetMale] / [targetFemale]);
 * [ageRules] adjust them for older ages. For [TargetKind.STAY_UNDER] the target is the ceiling.
 * [ul] is the tolerable upper limit (null = none set, which is NOT the same as "safe"); [ulScope]
 * says which amounts count toward it. Sodium is a REACH nutrient (AI 1500 mg) whose [ul] is the
 * 2300 mg CDRR: show the AI as the target and the CDRR as the limit.
 */
data class Nutrient(
    val id: String,
    val name: String,
    val shortName: String,
    /** Display unit, e.g. "mg" or "µg". [unitDetail] says what it is measured as (RAE, DFE, NE...). */
    val unit: String,
    val group: NutrientGroup,
    val kind: TargetKind,
    val targetMale: Double?,
    val targetFemale: Double?,
    val ul: Double?,
    val ulScope: UlScope = UlScope.ALL,
    val ageRules: List<AgeRule> = emptyList(),
    val info: NutrientInfo? = null,
    val unitDetail: String? = null,
    val ulNote: String? = null,
    /** True when the target is an Adequate Intake rather than an RDA. */
    val isAdequateIntake: Boolean = false,
    /** Applied to the target for vegetarians (iron 1.8, zinc 1.5). */
    val vegetarianMultiplier: Double = 1.0
) {
    /** True when more than the UL is only a problem for supplement-sourced amounts. */
    val ulSupplementOnly: Boolean get() = ulScope == UlScope.SUPPLEMENT_ONLY
}

/** Every tracked nutrient, in display order (vitamins, minerals, other). */
object NutrientCatalog {
    val all: List<Nutrient> = listOf(
        Nutrient(
            id = "vit_a",
            name = "Vitamin A",
            shortName = "Vit A",
            unit = "µg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 900.0,
            targetFemale = 700.0,
            ul = 3000.0,
            ulScope = UlScope.ALL,
            unitDetail = "RAE",
            ulNote = "preformed vitamin A only",
            info = NutrientInfo(
                does = "vision in low light; skin and lining tissues; immune defence; cell growth.",
                low = "night blindness, dry eyes and skin, more infections.",
                high = "preformed A (liver, supplements) can damage the liver, cause headaches, and cause birth defects in pregnancy. Beta-carotene from plants is converted only as needed.",
                sources = "liver, eggs, dairy, carrots, sweet potato, spinach, mango, pumpkin."
            )
        ),
        Nutrient(
            id = "vit_c",
            name = "Vitamin C",
            shortName = "Vit C",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 90.0,
            targetFemale = 75.0,
            ul = 2000.0,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "collagen for skin, tendons and gums; antioxidant; helps absorb iron from plant foods; immune function.",
                low = "fatigue, bleeding gums, slow wound healing, easy bruising (scurvy when severe).",
                high = "above the UL, diarrhoea and stomach upset; may raise kidney-stone risk in people prone to them.",
                sources = "amla, guava, citrus, kiwi, capsicum, tomatoes, broccoli."
            )
        ),
        Nutrient(
            id = "vit_d",
            name = "Vitamin D",
            shortName = "Vit D",
            unit = "µg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 15.0,
            targetFemale = 15.0,
            ul = 100.0,
            ulScope = UlScope.ALL,
            ageRules = listOf(AgeRule(AgeRuleKind.TARGET, 71, null, 20.0, 20.0)),
            info = NutrientInfo(
                does = "calcium and phosphorus absorption; bone strength; muscle function; immune signalling. Also made by skin in sunlight.",
                low = "weak or soft bones, bone pain, muscle weakness.",
                high = "too much calcium in the blood, nausea, kidney damage. Almost always from supplements.",
                sources = "sunlight, fatty fish, egg yolk, fortified milk, UV-exposed mushrooms."
            )
        ),
        Nutrient(
            id = "vit_e",
            name = "Vitamin E",
            shortName = "Vit E",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 15.0,
            targetFemale = 15.0,
            ul = 1000.0,
            ulScope = UlScope.SUPPLEMENT_ONLY,
            unitDetail = "α-tocopherol",
            info = NutrientInfo(
                does = "antioxidant that protects cell membranes; immune function.",
                low = "rare; nerve and muscle problems.",
                high = "supplements raise bleeding risk, especially with blood thinners.",
                sources = "nuts and seeds (almonds, sunflower seeds), vegetable oils, spinach."
            )
        ),
        Nutrient(
            id = "vit_k",
            name = "Vitamin K",
            shortName = "Vit K",
            unit = "µg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 120.0,
            targetFemale = 90.0,
            ul = null,
            ulScope = UlScope.ALL,
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "blood clotting; bone protein formation.",
                low = "easy bleeding and bruising.",
                high = "no known toxicity from food, but it interferes with warfarin-type blood thinners.",
                sources = "leafy greens (spinach, methi, kale), broccoli, fermented foods."
            )
        ),
        Nutrient(
            id = "b1",
            name = "Thiamin (B1)",
            shortName = "B1",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 1.2,
            targetFemale = 1.1,
            ul = null,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "turns carbohydrate into energy; nerve function.",
                low = "fatigue, irritability, nerve damage (beriberi). Heavy alcohol use raises the risk.",
                high = "no known toxicity.",
                sources = "whole grains, pulses, pork, seeds, fortified cereals."
            )
        ),
        Nutrient(
            id = "b2",
            name = "Riboflavin (B2)",
            shortName = "B2",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 1.3,
            targetFemale = 1.1,
            ul = null,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "energy metabolism; helps use other B vitamins.",
                low = "cracks at the corners of the mouth, sore tongue, eye irritation.",
                high = "no known toxicity (bright yellow urine is harmless).",
                sources = "milk, curd, eggs, meat, almonds, mushrooms."
            )
        ),
        Nutrient(
            id = "b3",
            name = "Niacin (B3)",
            shortName = "B3",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 16.0,
            targetFemale = 14.0,
            ul = 35.0,
            ulScope = UlScope.SUPPLEMENT_ONLY,
            unitDetail = "NE",
            info = NutrientInfo(
                does = "energy metabolism; DNA repair; skin and nerve health.",
                low = "rash in sunlight, diarrhoea, confusion (pellagra).",
                high = "supplement doses cause flushing; very high doses can harm the liver.",
                sources = "chicken, fish, peanuts, whole grains. The body also makes some from tryptophan in protein."
            )
        ),
        Nutrient(
            id = "b5",
            name = "Pantothenic acid (B5)",
            shortName = "B5",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 5.0,
            targetFemale = 5.0,
            ul = null,
            ulScope = UlScope.ALL,
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "part of coenzyme A; fat, carbohydrate and hormone metabolism.",
                low = "very rare; numbness or burning feet, fatigue.",
                high = "no known toxicity.",
                sources = "found in almost every food. Good amounts in eggs, meat, mushrooms, avocado, whole grains."
            )
        ),
        Nutrient(
            id = "b6",
            name = "Vitamin B6",
            shortName = "B6",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 1.3,
            targetFemale = 1.3,
            ul = 100.0,
            ulScope = UlScope.ALL,
            ageRules = listOf(AgeRule(AgeRuleKind.TARGET, 51, null, 1.7, 1.5)),
            info = NutrientInfo(
                does = "protein metabolism; making neurotransmitters; red blood cell formation.",
                low = "anaemia, skin rash, confusion, weakened immunity.",
                high = "long-term supplement use can cause nerve damage (numbness, poor coordination).",
                sources = "chickpeas, poultry, fish, potatoes, bananas."
            )
        ),
        Nutrient(
            id = "b7",
            name = "Biotin (B7)",
            shortName = "B7",
            unit = "µg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 30.0,
            targetFemale = 30.0,
            ul = null,
            ulScope = UlScope.ALL,
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "fat, carbohydrate and protein metabolism; keratin for hair and nails.",
                low = "rare; hair thinning, scaly rash.",
                high = "no known toxicity, but high-dose supplements can distort some blood tests (e.g. thyroid, troponin). Tell your doctor if you take them.",
                sources = "eggs, nuts, seeds, sweet potato."
            )
        ),
        Nutrient(
            id = "b9",
            name = "Folate (B9)",
            shortName = "B9",
            unit = "µg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 400.0,
            targetFemale = 400.0,
            ul = 1000.0,
            ulScope = UlScope.SUPPLEMENT_ONLY,
            unitDetail = "DFE",
            ulNote = "folic acid from supplements and fortified food",
            info = NutrientInfo(
                does = "making DNA and new cells; red blood cells; essential early in pregnancy to prevent neural-tube defects.",
                low = "anaemia with large red cells, fatigue, mouth sores.",
                high = "excess folic acid can hide a B12 deficiency.",
                sources = "leafy greens, pulses (rajma, chana, dal), fortified grains, citrus."
            )
        ),
        Nutrient(
            id = "b12",
            name = "Vitamin B12",
            shortName = "B12",
            unit = "µg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 2.4,
            targetFemale = 2.4,
            ul = null,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "nerve function; red blood cell formation; DNA synthesis.",
                low = "anaemia, numbness and tingling, memory problems. Common in vegetarians and vegans, and absorption falls with age.",
                high = "no known toxicity.",
                sources = "animal foods only (meat, fish, eggs, dairy) and fortified foods or supplements."
            )
        ),
        Nutrient(
            id = "choline",
            name = "Choline",
            shortName = "Choline",
            unit = "mg",
            group = NutrientGroup.VITAMIN,
            kind = TargetKind.REACH,
            targetMale = 550.0,
            targetFemale = 425.0,
            ul = 3500.0,
            ulScope = UlScope.ALL,
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "cell membranes; the neurotransmitter acetylcholine; liver fat transport.",
                low = "fatty liver, muscle damage.",
                high = "fishy body odour, low blood pressure, sweating.",
                sources = "eggs, meat, fish, soybeans, cruciferous vegetables."
            )
        ),
        Nutrient(
            id = "ca",
            name = "Calcium",
            shortName = "Ca",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 1000.0,
            targetFemale = 1000.0,
            ul = 2500.0,
            ulScope = UlScope.ALL,
            ageRules = listOf(AgeRule(AgeRuleKind.TARGET, 51, null, null, 1200.0), AgeRule(AgeRuleKind.TARGET, 71, null, 1200.0, 1200.0), AgeRule(AgeRuleKind.UL, 51, null, 2000.0, 2000.0)),
            info = NutrientInfo(
                does = "bones and teeth; muscle contraction; nerve signalling; clotting.",
                low = "low bone density over time, cramps.",
                high = "constipation, kidney stones, may reduce iron and zinc absorption.",
                sources = "milk, curd, paneer, ragi, sesame, tofu set with calcium, leafy greens."
            )
        ),
        Nutrient(
            id = "p",
            name = "Phosphorus",
            shortName = "P",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 700.0,
            targetFemale = 700.0,
            ul = 4000.0,
            ulScope = UlScope.ALL,
            ageRules = listOf(AgeRule(AgeRuleKind.UL, 71, null, 3000.0, 3000.0)),
            info = NutrientInfo(
                does = "bones; energy as ATP; cell membranes.",
                low = "rare; weakness, bone pain.",
                high = "a risk mainly with kidney disease (high blood phosphate).",
                sources = "dairy, meat, fish, pulses, nuts. Also added to processed foods and colas."
            )
        ),
        Nutrient(
            id = "mg",
            name = "Magnesium",
            shortName = "Mg",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 400.0,
            targetFemale = 310.0,
            ul = 350.0,
            ulScope = UlScope.SUPPLEMENT_ONLY,
            ageRules = listOf(AgeRule(AgeRuleKind.TARGET, 31, null, 420.0, 320.0)),
            info = NutrientInfo(
                does = "involved in hundreds of enzymes; muscle and nerve function; blood sugar control; bone.",
                low = "cramps, fatigue, irregular heartbeat.",
                high = "supplements cause diarrhoea. Food sources don't count toward the UL.",
                sources = "pumpkin seeds, almonds, cashews, spinach, pulses, whole grains, dark chocolate."
            )
        ),
        Nutrient(
            id = "na",
            name = "Sodium",
            shortName = "Na",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 1500.0,
            targetFemale = 1500.0,
            ul = 2300.0,
            ulScope = UlScope.ALL,
            ulNote = "CDRR: cutting back above this level lowers chronic-disease risk",
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "fluid balance; nerve impulses; muscle contraction.",
                low = "rare from diet; can occur after heavy sweating with only water replaced.",
                high = "raises blood pressure and cardiovascular risk. 1 g sodium ≈ 2.5 g salt.",
                sources = "salt, pickles, papad, sauces, processed and restaurant food."
            )
        ),
        Nutrient(
            id = "k",
            name = "Potassium",
            shortName = "K",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 3400.0,
            targetFemale = 2600.0,
            ul = null,
            ulScope = UlScope.ALL,
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "fluid balance; heart rhythm; counters sodium's effect on blood pressure.",
                low = "cramps, weakness, irregular heartbeat.",
                high = "from food, a concern mainly with kidney disease or certain blood-pressure drugs.",
                sources = "bananas, potatoes, coconut water, pulses, curd, spinach, tomatoes."
            )
        ),
        Nutrient(
            id = "cl",
            name = "Chloride",
            shortName = "Cl",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 2300.0,
            targetFemale = 2300.0,
            ul = 3600.0,
            ulScope = UlScope.ALL,
            ageRules = listOf(AgeRule(AgeRuleKind.TARGET, 51, 70, 2000.0, 2000.0), AgeRule(AgeRuleKind.TARGET, 71, null, 1800.0, 1800.0)),
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "fluid balance; stomach acid.",
                low = "rare.",
                high = "follows sodium, since most of it comes from salt.",
                sources = "salt."
            )
        ),
        Nutrient(
            id = "fe",
            name = "Iron",
            shortName = "Fe",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 8.0,
            targetFemale = 18.0,
            ul = 45.0,
            ulScope = UlScope.ALL,
            ageRules = listOf(AgeRule(AgeRuleKind.TARGET, 51, null, null, 8.0)),
            vegetarianMultiplier = 1.8,
            info = NutrientInfo(
                does = "haemoglobin, which carries oxygen; energy metabolism.",
                low = "anaemia, fatigue, breathlessness, pale skin. Common in menstruating women and vegetarians.",
                high = "stomach upset; serious overdose risk from supplements, especially in children.",
                sources = "red meat, liver, fish, pulses, spinach, jaggery, fortified cereals. Vitamin C boosts absorption from plants; tea and coffee with meals reduce it."
            )
        ),
        Nutrient(
            id = "zn",
            name = "Zinc",
            shortName = "Zn",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 11.0,
            targetFemale = 8.0,
            ul = 40.0,
            ulScope = UlScope.ALL,
            vegetarianMultiplier = 1.5,
            info = NutrientInfo(
                does = "immunity; wound healing; taste and smell; protein synthesis; testosterone production.",
                low = "frequent infections, slow healing, loss of taste, hair loss.",
                high = "nausea; long-term high doses cause copper deficiency.",
                sources = "meat, shellfish, pumpkin seeds, cashews, pulses, dairy."
            )
        ),
        Nutrient(
            id = "cu",
            name = "Copper",
            shortName = "Cu",
            unit = "µg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 900.0,
            targetFemale = 900.0,
            ul = 10000.0,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "iron metabolism; connective tissue; energy production; nerve health.",
                low = "anaemia, nerve problems (sometimes caused by excess zinc).",
                high = "liver damage, stomach upset.",
                sources = "liver, shellfish, nuts, seeds, dark chocolate, whole grains."
            )
        ),
        Nutrient(
            id = "mn",
            name = "Manganese",
            shortName = "Mn",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 2.3,
            targetFemale = 1.8,
            ul = 11.0,
            ulScope = UlScope.ALL,
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "bone formation; antioxidant enzymes; metabolism.",
                low = "rare.",
                high = "nerve problems, mainly from inhaled or water exposure.",
                sources = "whole grains, nuts, tea, pulses, pineapple."
            )
        ),
        Nutrient(
            id = "se",
            name = "Selenium",
            shortName = "Se",
            unit = "µg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 55.0,
            targetFemale = 55.0,
            ul = 400.0,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "antioxidant enzymes; thyroid hormone metabolism; immunity.",
                low = "rare; heart and thyroid problems.",
                high = "brittle hair and nails, garlic breath, nerve problems. Brazil nuts are very high (one nut can supply more than a day's target).",
                sources = "Brazil nuts, fish, eggs, meat, whole grains."
            )
        ),
        Nutrient(
            id = "i",
            name = "Iodine",
            shortName = "I",
            unit = "µg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 150.0,
            targetFemale = 150.0,
            ul = 1100.0,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "thyroid hormones, which set metabolic rate; brain development.",
                low = "goitre, hypothyroidism, fatigue, developmental problems in pregnancy.",
                high = "thyroid dysfunction.",
                sources = "iodised salt, seafood, dairy, eggs."
            )
        ),
        Nutrient(
            id = "cr",
            name = "Chromium",
            shortName = "Cr",
            unit = "µg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 35.0,
            targetFemale = 25.0,
            ul = null,
            ulScope = UlScope.ALL,
            ageRules = listOf(AgeRule(AgeRuleKind.TARGET, 51, null, 30.0, 20.0)),
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "may help insulin action; evidence is limited.",
                low = "very rare.",
                high = "no UL set.",
                sources = "broccoli, whole grains, meat, grape juice."
            )
        ),
        Nutrient(
            id = "mo",
            name = "Molybdenum",
            shortName = "Mo",
            unit = "µg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 45.0,
            targetFemale = 45.0,
            ul = 2000.0,
            ulScope = UlScope.ALL,
            info = NutrientInfo(
                does = "cofactor for enzymes that break down sulfur amino acids and toxins.",
                low = "extremely rare.",
                high = "rare; may interfere with copper.",
                sources = "pulses, whole grains, nuts."
            )
        ),
        Nutrient(
            id = "f",
            name = "Fluoride",
            shortName = "F",
            unit = "mg",
            group = NutrientGroup.MINERAL,
            kind = TargetKind.REACH,
            targetMale = 4.0,
            targetFemale = 3.0,
            ul = 10.0,
            ulScope = UlScope.ALL,
            isAdequateIntake = true,
            info = NutrientInfo(
                does = "strengthens tooth enamel and bone.",
                low = "more tooth decay.",
                high = "mottled teeth; with long-term excess, bone problems (an issue in some Indian groundwater areas).",
                sources = "fluoridated water, tea, fish."
            )
        ),
        Nutrient(
            id = "fiber",
            name = "Fiber",
            shortName = "Fiber",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.REACH,
            targetMale = 38.0,
            targetFemale = 25.0,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "sugar",
            name = "Total sugar",
            shortName = "Sugar",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.SHOW_ONLY,
            targetMale = null,
            targetFemale = null,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "sugar_added",
            name = "Added sugar",
            shortName = "Added sugar",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.STAY_UNDER,
            targetMale = 50.0,
            targetFemale = 50.0,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "sat_fat",
            name = "Saturated fat",
            shortName = "Sat fat",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.STAY_UNDER,
            targetMale = 20.0,
            targetFemale = 20.0,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "mono_fat",
            name = "Monounsaturated fat",
            shortName = "Mono fat",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.SHOW_ONLY,
            targetMale = null,
            targetFemale = null,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "poly_fat",
            name = "Polyunsaturated fat",
            shortName = "Poly fat",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.SHOW_ONLY,
            targetMale = null,
            targetFemale = null,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "trans_fat",
            name = "Trans fat",
            shortName = "Trans fat",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.STAY_UNDER,
            targetMale = 0.0,
            targetFemale = 0.0,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "cholesterol",
            name = "Cholesterol",
            shortName = "Cholest.",
            unit = "mg",
            group = NutrientGroup.OTHER,
            kind = TargetKind.STAY_UNDER,
            targetMale = 300.0,
            targetFemale = 300.0,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "omega3",
            name = "Omega-3 (ALA + EPA + DHA)",
            shortName = "Omega-3",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.REACH,
            targetMale = 1.6,
            targetFemale = 1.1,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "water",
            name = "Water",
            shortName = "Water",
            unit = "ml",
            group = NutrientGroup.OTHER,
            kind = TargetKind.REACH,
            targetMale = 3000.0,
            targetFemale = 2200.0,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "caffeine",
            name = "Caffeine",
            shortName = "Caffeine",
            unit = "mg",
            group = NutrientGroup.OTHER,
            kind = TargetKind.STAY_UNDER,
            targetMale = 400.0,
            targetFemale = 400.0,
            ul = null,
            ulScope = UlScope.ALL
        ),
        Nutrient(
            id = "alcohol",
            name = "Alcohol",
            shortName = "Alcohol",
            unit = "g",
            group = NutrientGroup.OTHER,
            kind = TargetKind.STAY_UNDER,
            targetMale = null,
            targetFemale = null,
            ul = null,
            ulScope = UlScope.ALL
        )
    )

    private val index: Map<String, Nutrient> = all.associateBy { it.id }

    fun byId(id: String): Nutrient? = index[id]

    fun group(group: NutrientGroup): List<Nutrient> = all.filter { it.group == group }

    /** Pinned by default: the nutrients people most often fall short of or overshoot. */
    val defaultPinnedIds: List<String> = listOf("vit_d", "b12", "fe", "ca", "mg", "na", "k", "zn")
}

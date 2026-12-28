package com.ashrdev.aznd.ui.body.shape

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.body3d.AbAnatomy
import com.ashrdev.aznd.ui.body3d.AxisUnit
import com.ashrdev.aznd.ui.body3d.BodyParts
import com.ashrdev.aznd.ui.body3d.BodyReference
import com.ashrdev.aznd.ui.body3d.BodyRig
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.FaceShape
import com.ashrdev.aznd.ui.body3d.FatArea
import com.ashrdev.aznd.ui.body3d.FatForm
import com.ashrdev.aznd.ui.body3d.FatModel
import com.ashrdev.aznd.ui.body3d.MuscleForm
import com.ashrdev.aznd.ui.body3d.MuscleFormShape
import com.ashrdev.aznd.ui.body3d.SkeletalAxis
import com.ashrdev.aznd.ui.body3d.SkeletalRegion
import com.ashrdev.aznd.ui.body3d.ResolvedSkeleton
import com.ashrdev.aznd.ui.body3d.SkeletonShape
import com.ashrdev.aznd.ui.common.sliders.AxisRange
import com.ashrdev.aznd.ui.common.sliders.SliderAxis
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The two sides a value can be set for. */
enum class BodySide(val label: String) { BOTH("Both"), LEFT("Left"), RIGHT("Right") }

/** What can be set on a part of the body. */
enum class ControlKind(val label: String) { SIZE("Size"), MUSCLES("Muscles"), LINES("Lines"), GAP("Chest gap"), INSERTIONS("Insertions"), FULLNESS("Shape") }

/** A part of the figure with the view that shows it best: turn, zoom and height. */
interface ShapeArea {
    val label: String
    val yaw: Float
    val zoom: Float
    val focus: Float
}

/** A part of the body as the Muscle page divides it, with the view that shows it best and what belongs to it. [stems] are the muscles, [growth] those of them with a size of their own. */
enum class BodyArea(
    override val label: String,
    override val yaw: Float,
    override val zoom: Float,
    override val focus: Float,
    val sites: List<MeasurementSite>,
    val growth: List<String>,
    val stems: List<String>,
    /** Its name where there is little room. */
    val short: String
) : ShapeArea {
    WHOLE("Whole body", 0f, 1f, 0.5f, listOf(MeasurementSite.NECK, MeasurementSite.CHEST, MeasurementSite.BICEP_LEFT, MeasurementSite.FOREARM_LEFT, MeasurementSite.WAIST, MeasurementSite.HIPS, MeasurementSite.THIGH_LEFT, MeasurementSite.CALF_LEFT), emptyList(), emptyList(), "Body"),
    NECK("Neck and traps", 180f, 2.6f, 0.84f, listOf(MeasurementSite.NECK), listOf("trapezius", "sternocleidomastoid"), listOf("trapezius", "sternocleidomastoid", "splenius", "scalenes", "deep_neck", "levator_scapulae"), "Neck"),
    SHOULDERS("Shoulders", 25f, 2.4f, 0.78f, emptyList(), listOf("deltoid", "rotator_cuff"), listOf("deltoid", "rotator_cuff"), "Delts"),
    CHEST("Chest", 0f, 2.3f, 0.73f, listOf(MeasurementSite.CHEST), listOf("pectoralis_major", "serratus_anterior"), listOf("pectoralis_major", "pectoralis_minor", "serratus_anterior"), "Chest"),
    BACK("Back", 180f, 2f, 0.7f, emptyList(), listOf("latissimus_dorsi", "teres_major", "rhomboids", "erector_spinae"), listOf("latissimus_dorsi", "teres_major", "rhomboids", "erector_spinae", "trapezius", "quadratus_lumborum"), "Back"),
    CORE("Abs and waist", 0f, 2.3f, 0.64f, listOf(MeasurementSite.WAIST), listOf("rectus_abdominis", "abdominal_obliques"), listOf("rectus_abdominis", "abdominal_obliques", "transversus_abdominis"), "Core"),
    UPPER_ARMS("Upper arms", 20f, 2f, 0.7f, listOf(MeasurementSite.BICEP_LEFT), listOf("biceps_brachii", "brachialis", "triceps_brachii"), listOf("biceps_brachii", "brachialis", "triceps_brachii", "coracobrachialis"), "Arms"),
    FOREARMS("Forearms", 0f, 1.9f, 0.54f, listOf(MeasurementSite.FOREARM_LEFT), listOf("brachioradialis", "forearm_extensors", "wrist_flexors", "finger_flexors"), listOf("brachioradialis", "forearm_extensors", "wrist_flexors", "finger_flexors", "pronator_teres", "supinator", "anconeus", "thenar_muscles", "hypothenar_muscles", "adductor_pollicis", "interossei", "lumbricals"), "Forearms"),
    HIPS("Glutes and hips", 180f, 2.3f, 0.53f, listOf(MeasurementSite.HIPS), listOf("gluteus_maximus", "gluteus_medius_minimus", "tensor_fasciae_latae"), listOf("gluteus_maximus", "gluteus_medius_minimus", "tensor_fasciae_latae", "deep_hip_rotators", "iliopsoas"), "Hips"),
    THIGHS("Thighs", 15f, 2f, 0.4f, listOf(MeasurementSite.THIGH_LEFT), listOf("quadriceps", "hamstrings", "adductors", "sartorius"), listOf("quadriceps", "hamstrings", "adductors", "sartorius"), "Thighs"),
    LOWER_LEGS("Calves", 160f, 2f, 0.17f, listOf(MeasurementSite.CALF_LEFT), listOf("gastrocnemius", "soleus", "tibialis_anterior", "fibularis"), listOf("gastrocnemius", "soleus", "tibialis_anterior", "fibularis", "toe_extensors", "deep_posterior_leg", "foot_intrinsics"), "Calves");

    private val forms: List<MuscleForm> get() = MuscleForm.entries.filter { areaOf(it) == this }

    /** The trapezius has one value of each sort, which do not earn a page each. */
    internal fun forms(kind: ControlKind): List<MuscleForm> = when {
        kind == ControlKind.GAP -> if (this == CHEST) GapType.forms else emptyList()
        this == NECK -> if (kind == ControlKind.FULLNESS) forms else emptyList()
        kind == ControlKind.INSERTIONS -> forms.filter { it.innate && it !in GapType.forms }
        kind == ControlKind.FULLNESS -> forms.filter { !it.innate }
        else -> emptyList()
    }

    val kinds: List<ControlKind> get() = ControlKind.entries.filter { k ->
        when (k) {
            ControlKind.SIZE -> true
            ControlKind.MUSCLES -> this == WHOLE
            ControlKind.INSERTIONS -> this == WHOLE || forms(k).isNotEmpty()
            ControlKind.FULLNESS -> forms(k).isNotEmpty()
            ControlKind.LINES -> this == CORE
            ControlKind.GAP -> this == CHEST
        }
    }

    /** Whether anything of [kind] differs between the sides. */
    fun sided(kind: ControlKind): Boolean = when (kind) {
        ControlKind.SIZE, ControlKind.MUSCLES, ControlKind.FULLNESS, ControlKind.GAP -> true
        ControlKind.INSERTIONS -> this != WHOLE
        ControlKind.LINES -> false
    }

    companion object {
        /** The parts of the body the way they follow each other round it, for all muscles in one ring. */
        val around = listOf(NECK, SHOULDERS, CHEST, UPPER_ARMS, FOREARMS, CORE, HIPS, THIGHS, LOWER_LEGS, BACK)

        private fun areaOf(f: MuscleForm): BodyArea = when (f.muscle) {
            "Biceps brachii", "Brachialis", "Triceps brachii" -> UPPER_ARMS
            "Forearm", "Brachioradialis", "Wrist flexors", "Forearm extensors" -> FOREARMS
            "Deltoid" -> SHOULDERS
            "Pectoralis major", "Serratus anterior" -> CHEST
            "Trapezius" -> if (f == MuscleForm.TRAPEZIUS_SLOPE || f == MuscleForm.TRAPEZIUS_PEAK) NECK else BACK
            "Latissimus dorsi", "Teres major", "Erector spinae" -> BACK
            "External oblique", "Rectus abdominis" -> CORE
            "Gluteus maximus", "Gluteus medius" -> HIPS
            "Vastus medialis", "Vastus lateralis", "Rectus femoris", "Hamstrings", "Adductors" -> THIGHS
            else -> LOWER_LEGS
        }

        /** The area a tapped part of the model belongs to. */
        fun ofPart(name: String): BodyArea? {
            val stem = BodyRig.stem(BodyParts.baseName(name))
            return entries.firstOrNull { stem in it.stems }
        }
    }
}

/** A part of the skeleton as the Body page divides it. [bones] are the parts of the model it colours. */
enum class FrameArea(
    override val label: String,
    override val yaw: Float,
    override val zoom: Float,
    override val focus: Float,
    val bones: List<String>,
    private val regions: List<SkeletalRegion>
) : ShapeArea {
    WHOLE("Height", 0f, 1f, 0.5f, emptyList(), emptyList()),
    HEAD("Head and neck", 25f, 2.8f, 0.87f, listOf("skull", "cervical_spine"), listOf(SkeletalRegion.SKULL, SkeletalRegion.CERVICAL_SPINE)),
    SHOULDERS("Shoulders", 0f, 2.4f, 0.79f, listOf("clavicle", "scapula"), listOf(SkeletalRegion.PECTORAL_GIRDLE)),
    TRUNK("Ribs and spine", 35f, 2f, 0.68f, listOf("rib_cage", "thoracic_spine", "lumbar_spine"), listOf(SkeletalRegion.THORAX, SkeletalRegion.LUMBAR_SPINE)),
    PELVIS("Pelvis", 0f, 2.6f, 0.54f, listOf("pelvis"), listOf(SkeletalRegion.PELVIS)),
    ARMS("Arms", 0f, 1.7f, 0.64f, listOf("humerus", "radius", "ulna"), listOf(SkeletalRegion.ARM, SkeletalRegion.FOREARM)),
    HANDS("Hands", 0f, 2.2f, 0.45f, listOf("hand_skeleton"), listOf(SkeletalRegion.HAND)),
    THIGHS("Thighs and knees", 0f, 2f, 0.38f, listOf("femur", "patella"), listOf(SkeletalRegion.THIGH)),
    SHINS("Shins and feet", 20f, 2f, 0.16f, listOf("tibia", "fibula", "foot_skeleton", "toe_bones"), listOf(SkeletalRegion.LEG, SkeletalRegion.FOOT));

    internal val axes: List<SkeletalAxis> get() = SkeletalAxis.entries.filter { it.region in regions }
    val sided: Boolean get() = axes.any { it.sided }

    companion object {
        fun ofPart(name: String): FrameArea? = BodyParts.baseName(name).let { base -> entries.firstOrNull { base in it.bones } }
    }
}

/** How far down the bellies of the muscles reach, for the whole body or one area: the forms that say so, all moved together. */
enum class InsertionPreset(val label: String, val value: Float) {
    SHORT("Short", -0.8f), AVERAGE("Average", 0f), LONG("Long", 0.8f);

    companion object {
        private val ends = listOf(
            MuscleForm.BICEPS_DISTAL, MuscleForm.TRICEPS_DISTAL, MuscleForm.TRICEPS_MEDIAL_HEAD, MuscleForm.FOREARM_DISTAL, MuscleForm.BRACHIORADIALIS_ORIGIN,
            MuscleForm.DELTOID_INSERTION, MuscleForm.PECTORAL_MEDIAL, MuscleForm.PECTORAL_LATERAL, MuscleForm.TRAPEZIUS_LOWER, MuscleForm.LATISSIMUS_LOWER,
            MuscleForm.OBLIQUE_LOWER, MuscleForm.VASTUS_MEDIALIS_DISTAL, MuscleForm.RECTUS_FEMORIS_DISTAL, MuscleForm.HAMSTRING_DISTAL,
            MuscleForm.GASTROCNEMIUS_DISTAL, MuscleForm.SOLEUS_DISTAL, MuscleForm.TIBIALIS_ANTERIOR_DISTAL
        )

        fun endsOf(area: BodyArea): List<MuscleForm> = if (area == BodyArea.WHOLE) ends else area.forms(ControlKind.INSERTIONS).filter { it in ends }

        private fun innate(area: BodyArea): List<MuscleForm> =
            if (area == BodyArea.WHOLE) MuscleForm.entries.filter { it.innate && it != MuscleForm.TRAPEZIUS_PEAK && it !in GapType.forms } else area.forms(ControlKind.INSERTIONS)

        /** The preset the area has now, null when its sliders were moved one by one. */
        fun of(area: BodyArea, custom: BodyCustom): InsertionPreset? {
            val ends = endsOf(area)
            return entries.firstOrNull { p ->
                innate(area).all { f ->
                    val want = if (f in ends) p.value else 0f
                    abs(custom.forms.value(f, true) - want) < 0.005f && abs(custom.forms.value(f, false) - want) < 0.005f
                }
            }
        }
    }

    fun applied(area: BodyArea, custom: BodyCustom): BodyCustom {
        var forms = custom.forms
        for (f in innate(area)) forms = forms.without(f, BodySide.BOTH)
        if (value != 0f) for (f in endsOf(area)) forms = forms.with(f, value)
        return custom.copy(forms = forms)
    }
}

/**
 * The ways the two sides of the chest meet over the breastbone. [points] are the values from its top to its lower end; the width, height and taper of the whole gap
 * come on top.
 */
enum class GapType(val label: String, private vararg val points: Float) {
    AVERAGE("Average", 0f, 0f, 0f, 0f, 0f),
    CLOSED("Closed", -1f, -1f, -1f, -1f, -1f),
    NOTCH("Notch below", -1f, -1f, -1f, -0.75f, 0.45f),
    WEDGE("Wedge", -0.9f, -0.95f, -0.55f, 0.65f, 1f),
    OPENS_UP("Opens up", 1f, 0.6f, -0.2f, -0.85f, -1f),
    HOURGLASS("Hourglass", 0.8f, -0.2f, -1f, -0.2f, 0.8f),
    ALMOND("Almond", -0.8f, 0.2f, 0.8f, 0.2f, -0.8f),
    WIDE("Wide", 0.8f, 0.8f, 0.8f, 0.8f, 0.8f);

    fun applied(custom: BodyCustom, side: BodySide): BodyCustom {
        var forms = custom.forms
        for (f in whole) forms = forms.without(f, side)
        places.forEachIndexed { i, f ->
            forms = when {
                side != BodySide.BOTH -> forms.with(f, side == BodySide.LEFT, points[i])
                points[i] == 0f -> forms.without(f, side)
                else -> forms.with(f, points[i])
            }
        }
        return custom.copy(forms = forms)
    }

    companion object {
        private val places = listOf(
            MuscleForm.PECTORAL_GAP_TOP, MuscleForm.PECTORAL_GAP_UPPER, MuscleForm.PECTORAL_GAP_MIDDLE, MuscleForm.PECTORAL_GAP_LOWER, MuscleForm.PECTORAL_GAP_BOTTOM
        )
        private val whole = listOf(MuscleForm.PECTORAL_GAP, MuscleForm.PECTORAL_GAP_HEIGHT, MuscleForm.PECTORAL_GAP_TAPER)

        /** Everything about the gap, the points from top to bottom first. */
        internal val forms = places + whole

        /** The type the gap has on [side], null when its points were moved one by one. */
        fun of(custom: BodyCustom, side: BodySide): GapType? = entries.firstOrNull { t ->
            places.withIndex().all { (i, f) ->
                (side == BodySide.RIGHT || abs(custom.forms.value(f, true) - t.points[i]) < 0.005f) && (side == BodySide.LEFT || abs(custom.forms.value(f, false) - t.points[i]) < 0.005f)
            }
        }
    }
}

internal fun MuscleFormShape.without(f: MuscleForm, side: BodySide): MuscleFormShape = when (side) {
    BodySide.BOTH -> MuscleFormShape(values - f, left - f, right - f)
    BodySide.LEFT -> copy(left = left - f)
    BodySide.RIGHT -> copy(right = right - f)
}

private fun SkeletonShape.without(a: SkeletalAxis, side: BodySide): SkeletonShape = when (side) {
    BodySide.BOTH -> copy(values = values - a, left = left - a, right = right - a)
    BodySide.LEFT -> copy(left = left - a)
    BodySide.RIGHT -> copy(right = right - a)
}

/** The logged values behind one of an area for [side]; the areas name the left one of a pair. */
internal fun sitesOf(site: MeasurementSite, side: BodySide): List<MeasurementSite> {
    val right = when (site) {
        MeasurementSite.BICEP_LEFT -> MeasurementSite.BICEP_RIGHT
        MeasurementSite.FOREARM_LEFT -> MeasurementSite.FOREARM_RIGHT
        MeasurementSite.THIGH_LEFT -> MeasurementSite.THIGH_RIGHT
        MeasurementSite.CALF_LEFT -> MeasurementSite.CALF_RIGHT
        else -> return listOf(site)
    }
    return when (side) { BodySide.BOTH -> listOf(site, right); BodySide.LEFT -> listOf(site); BodySide.RIGHT -> listOf(right) }
}

/** Makes the [SliderAxis] of everything that can be set, for the state the store has now. */
internal class BodyControls(private val now: () -> Long, private val balance: BodyBalance, private val scope: CoroutineScope) {
    private val store = BodyShapeStore

    /** What the user pushed for past a limit, waiting for a yes. */
    var demand by mutableStateOf<Demand?>(null)

    /** Whether it is being worked out what has to give way. */
    var asking by mutableStateOf(false)
        private set

    /** The value last pushed past its limit and when. */
    private var pushed = "" to 0L

    /** Counts the pulls that wanted [id] past its limit: the second one in a row asks whether the others should give way, which [work] finds out. */
    private fun push(id: String, work: suspend () -> Demand) {
        val at = now()
        val again = pushed.first == id
        // a button that is held down is one try
        if (again && at - pushed.second < SAME_TRY_MS) { pushed = id to at; return }
        pushed = id to at
        if (again && !asking) scope.launch {
            asking = true
            try { demand = work() } finally { asking = false }
        }
    }

    fun force(d: Demand) {
        demand = null
        pushed = "" to 0L
        store.commit()
        store.edit(d.custom)
        store.commit()
    }

    fun axes(area: BodyArea, kind: ControlKind, side: BodySide): List<SliderAxis> = when (kind) {
        ControlKind.SIZE -> area.sites.map { size(it, side) } + area.growth.map { growth(it, side) }
        ControlKind.INSERTIONS, ControlKind.FULLNESS, ControlKind.GAP -> area.forms(kind).map { form(it, side) }
        ControlKind.LINES -> lines()
        ControlKind.MUSCLES -> BodyArea.around.flatMap { a -> a.growth.map { growth(it, side, a.short) } }
    }

    /** How much of the body is fat. */
    fun percentAxis(): SliderAxis {
        val female = store.sex == Sex.FEMALE
        val cover = store.cover
        val value = cover.fat.percent
        val usual = if (female) 25.8f..49.8f else 15.5f..37.2f
        val range = AxisRange(if (female) 11f else 6f, FatModel.median(if (female) 1f else 0f), if (female) 55f else 45f, usual)
        return axis(
            "fat", "Body fat", "", "", "", range, value, value, BodySide.BOTH, "%", 0.5f, store.custom.fat.percent != null, { it }, ::tenths, { "${tenths(it)} %" }, reach = FatModel.LEAST..FatModel.MOST,
            write = { c, _, v -> c.copy(fat = c.fat.copy(percent = v)) }, clear = { c -> c.copy(fat = c.fat.copy(percent = null)) }
        )
    }

    /**
     * Where the fat is: each place against what is usual for the body fat, told as the thickness it comes to. All of them share the same fat, so more in one place is
     * a little less in the others.
     */
    fun fatAxes(): List<SliderAxis> = FatArea.entries.map { a ->
        val value = store.custom.fat.amounts[a] ?: 0f
        val thick = balance.fat?.thickness?.get(a.lead.ordinal)?.coerceAtLeast(0.1f)
        fatAxis(
            "fat-${a.name}", SizeStatistics.fat(a), SizeStatistics.fatPlace(a), "Lean", "Full", value, thick, "mm", a.spread(if (store.sex == Sex.FEMALE) 1f else 0f),
            write = { c, v -> c.copy(fat = c.fat.copy(amounts = if (v == 0f) c.fat.amounts - a else c.fat.amounts + (a to v))) }
        )
    } + store.custom.fat.inside.let { value ->
        fatAxis(
            "fat-inside", "Inside", "Visceral fat, between the organs", "Little", "Much", value, balance.fat?.mass?.organs?.coerceAtLeast(0.01f), "kg", FatModel.ORGAN_SPREAD,
            write = { c, v -> c.copy(fat = c.fat.copy(inside = v)) }
        )
    }

    /** The finer differences of the outline. */
    fun fatForms(): List<SliderAxis> = FatForm.entries.filter { !it.isBust }.map(::formAxis)

    private val bustForms = listOf(
        FatForm.BUST_DROP, FatForm.BUST_FULLNESS, FatForm.BUST_WIDTH, FatForm.BUST_TAPER, FatForm.BUST_DISTANCE, FatForm.BUST_TURN, FatForm.BUST_HEIGHT, FatForm.BUST_SIDES,
        FatForm.BUST_SUPPORT
    )

    /** The bust: how much of it there is, its shape, its place on the chest and the garment that holds it. */
    fun bust(): List<SliderAxis> = listOf(
        fatAxis(
            "fat-bust", "Size", "Each side", "Nearly flat", "Very large", store.custom.fat.bust, balance.fat?.bust?.let { it * 1000f }, "ml", 1f,
            write = { c, v -> c.copy(fat = c.fat.copy(bust = v)) }, ends = bustAt(BUST_LEAST)..bustAt(BUST_MOST), usual = bustAt(0.41f, true)..bustAt(1.8f, true),
            turned = { FatModel.bustAmount(store.custom.fat.bust, it) }, reach = -FatArea.MOST..bustAt(FatModel.BUST_LARGEST)
        )
    ) + bustForms.map(::formAxis)

    /** The value that gives a bust of [litres] each side at the body fat there is now, or that many times the usual one. */
    private fun bustAt(litres: Float, times: Boolean = false): Float = FatModel.bustAmount(0f, if (times) litres else litres / FatModel.bust(store.cover.fat.copy(bust = 0f)))

    private fun formAxis(f: FatForm): SliderAxis {
        val value = store.custom.fat.forms[f] ?: 0f
        val (less, more) = SizeStatistics.fatEnds(f)
        fun hundred(v: Float) = signed((v * 100f).roundToInt())
        val low = if (f == FatForm.BACK_ROLL) 0f else if (f == FatForm.BUST_SUPPORT) -1f else -FatForm.MOST
        val high = if (f == FatForm.BUST_SUPPORT) 1f else FatForm.MOST
        val end = min(high, FORM_HIGH)
        return axis(
            "fatform-${f.name}", SizeStatistics.fatForm(f), SizeStatistics.fatFormDetail(f), less, more, if (low == 0f) AxisRange(-0.01f, 0f, end, -0.01f..1f) else AxisRange(-end, 0f, end, -1f..1f),
            value, value, BodySide.BOTH, "", 0.02f, value != 0f, { it / 100f }, ::hundred, ::hundred, reach = (if (low == 0f) -0.01f else low)..high,
            write = { c, _, v -> c.copy(fat = c.fat.copy(forms = if (v == 0f || low == 0f && v < 0f) c.fat.forms - f else c.fat.forms + (f to v))) },
            clear = { c -> c.copy(fat = c.fat.copy(forms = c.fat.forms - f)) }
        )
    }

    /** The values of one part of the face. */
    fun faceAxes(part: FacePart): List<SliderAxis> = part.controls.map { f ->
        val value = store.custom.face.sliders[f] ?: 0f
        val low = if (f.least == 0f) -0.01f else -1f
        fun hundred(v: Float) = signed((v * 100f).roundToInt())
        axis(
            "face-${f.name}", f.label, f.hint, f.low, f.high, AxisRange(low, 0f, 1f, low * 0.6f..0.6f), value, value, BodySide.BOTH, "", 0.02f, value != 0f, { it / 100f }, ::hundred, ::hundred,
            write = { c, _, v -> c.copy(face = c.face.copy(sliders = if (v == 0f || f.least == 0f && v < 0f) c.face.sliders - f else c.face.sliders + (f to v))) },
            clear = { c -> c.copy(face = c.face.copy(sliders = c.face.sliders - f)) }
        )
    }

    /** The age of the face, in years. */
    fun ageAxis(): SliderAxis {
        val age = store.custom.face.age
        val usual = FaceShape().age
        return axis(
            "face-age", "Age", "Deeper folds, softer skin and longer ears and nose come with the years.", "18", "90", AxisRange(FaceShape.YOUNGEST, 45f, FaceShape.OLDEST, 20f..70f), age, age, BodySide.BOTH, "", 1f, age != usual,
            { it }, { "${it.roundToInt()}" }, { "${it.roundToInt()} years" }, write = { c, _, v -> c.copy(face = c.face.copy(age = v)) }, clear = { c -> c.copy(face = c.face.copy(age = usual)) }
        )
    }

    /** How much of the face comes from each of the three kinds of proportions. */
    fun mixAxes(): List<SliderAxis> = FaceShape.PROPORTIONS.mapIndexed { i, name ->
        val value = store.custom.face.mix[i]
        fun hundred(v: Float) = "${(v * 100f).roundToInt()}"
        fun with(c: BodyCustom, v: Float) = c.copy(face = c.face.copy(mix = c.face.mix.mapIndexed { k, old -> if (k == i) v else old }))
        axis(
            "face-mix-$i", name, "One of three sets of proportions the face is mixed from. What counts is how they compare.", "None", "Most", AxisRange(0f, 0.5f, 1f, 0f..1f), value, value, BodySide.BOTH, "%", 0.02f, value != 1f,
            { it / 100f }, ::hundred, { "${hundred(it)} %" }, write = { c, _, v -> with(c, v) }, clear = { c -> with(c, 1f) }
        )
    }

    /** [now] is what [value] comes to in [unit], which grows with it by [spread]; [turned] is the value that makes it so many times as much. */
    private fun fatAxis(
        id: String, label: String, detail: String, less: String, more: String, value: Float, now: Float?, unit: String, spread: Float, write: (BodyCustom, Float) -> BodyCustom,
        ends: ClosedFloatingPointRange<Float> = -FAT_HIGH..FAT_HIGH, usual: ClosedFloatingPointRange<Float> = -1f..1f, turned: (Float) -> Float = { value + ln(it) / spread },
        reach: ClosedFloatingPointRange<Float> = -FatArea.MOST..FatArea.MOST
    ): SliderAxis {
        fun number(v: Float) = now?.let { if (it < 10f) tenths(it) else "${it.roundToInt()}" } ?: signed((v * 50f).roundToInt())
        return axis(
            id, label, detail, less, more, AxisRange(minOf(ends.start, -0.1f), 0f, maxOf(ends.endInclusive, 0.1f), maxOf(ends.start, usual.start)..minOf(maxOf(ends.endInclusive, 0.1f), usual.endInclusive)), value, value, BodySide.BOTH, if (now == null) "" else unit, 0.05f, value != 0f,
            { typed -> if (now == null) typed / 50f else turned(typed.coerceAtLeast(0.05f) / now) }, ::number, { if (now == null) number(it) else "${number(it)} $unit" }, reach = reach,
            write = { c, _, v -> write(c, v) }, clear = { write(it, 0f) }
        )
    }

    fun axes(area: FrameArea, side: BodySide): List<SliderAxis> =
        if (area == FrameArea.WHOLE) listOf(size(MeasurementSite.HEIGHT, side)) else area.axes.map { bone(it, side) }

    private fun all(area: ShapeArea): List<SliderAxis> = when (area) {
        is BodyArea -> area.kinds.flatMap { axes(area, it, BodySide.BOTH) }
        is FrameArea -> axes(area, BodySide.BOTH)
        else -> emptyList()
    }

    /** Whether anything of [area] was changed. */
    fun changed(area: ShapeArea): Boolean = all(area).any { it.changed } || (area == BodyArea.CORE && store.custom.abs != null) || (area == FrameArea.WHOLE && store.custom.keepProportions)

    fun reset(area: ShapeArea) {
        for (a in all(area)) if (a.changed) a.onReset()
        if (area == BodyArea.WHOLE) store.edit(InsertionPreset.AVERAGE.applied(BodyArea.WHOLE, store.custom))
        if (area == BodyArea.CORE) store.edit(store.custom.copy(abs = null))
        if (area == FrameArea.WHOLE) store.edit(store.custom.copy(keepProportions = false))
        store.commit()
    }

    private fun edit(f: (BodyCustom) -> BodyCustom) = store.edit(f(store.custom))

    /**
     * The axis of a value that lies at [left] and [right]. When the two differ, a change for both moves them by the same amount and keeps the difference.
     * The slider covers [range], which is what people come to; a typed number may go on to [reach].
     * [scale] turns a typed number into the value and [step] is the finest change. The value stays inside [limits], which others set, and [beyond] hears what was wanted past them.
     */
    private fun axis(
        id: String, label: String, detail: String, less: String, more: String, range: AxisRange, left: Float, right: Float, side: BodySide,
        unit: String, step: Float, changed: Boolean, scale: (Float) -> Float, number: (Float) -> String, text: (Float) -> String,
        write: (BodyCustom, BodySide, Float) -> BodyCustom, clear: (BodyCustom) -> BodyCustom,
        reach: ClosedFloatingPointRange<Float> = range.low..range.high, limits: ClosedFloatingPointRange<Float> = reach, beyond: (Float) -> Unit = {}, group: String = ""
    ): SliderAxis {
        val apart = side == BodySide.BOTH && abs(left - right) > step * 0.5f
        val value = when (side) { BodySide.BOTH -> (left + right) / 2f; BodySide.LEFT -> left; BodySide.RIGHT -> right }
        val low = limits.start.coerceIn(reach)
        val high = limits.endInclusive.coerceIn(low, reach.endInclusive)
        fun limited(v: Float) = v.coerceIn(low, high)
        fun past(v: Float) = changed && (v > range.high + step * 0.51f || v < range.low - step * 0.51f)
        fun set(v: Float) = edit { c ->
            if (apart) (v - value).let { d -> write(write(c, BodySide.LEFT, limited(left + d)), BodySide.RIGHT, limited(right + d)) }
            else write(c, side, limited(v))
        }
        fun step(v: Float) {
            if ((v < low - step * 0.01f && low > reach.start) || (v > high + step * 0.01f && high < reach.endInclusive)) beyond(v.coerceIn(reach))
            set(v)
            store.commit()
        }
        return SliderAxis(
            id = id, label = label, detail = detail, position = range.position(value), less = less, more = more, unit = unit,
            text = if (apart) "L ${number(left)} · R ${number(right)}" else text(value), typed = number(value),
            usual = range.usual?.let { range.position(it.start)..range.position(it.endInclusive) },
            changed = changed, beyond = if (apart) past(left) || past(right) else past(value), group = group, floor = range.position(low), ceiling = range.position(high),
            onChange = { p ->
                // the middle holds a little, so that it can be found again
                val q = if (abs(p - 0.5f) < 0.012f) 0.5f else p
                set((range.value(q) / step).roundToInt() * step)
            },
            onNudge = { d -> (value + d * step).let { to -> step(if (d > 0) to.coerceAtMost(maxOf(range.high, value)) else to.coerceAtLeast(minOf(range.low, value))) } },
            onType = { step(scale(it)) },
            onReset = { edit(clear); store.commit() },
            onNatural = {
                fun back(v: Float) = v.coerceIn(range.low, range.high)
                edit { c -> if (apart) write(write(c, BodySide.LEFT, back(left)), BodySide.RIGHT, back(right)) else write(c, side, back(value)) }
                store.commit()
            },
            onDone = { store.commit() },
            onBlocked = { p -> beyond(range.value(p)) }
        )
    }

    private fun size(site: MeasurementSite, side: BodySide): SliderAxis {
        val both = sitesOf(site, BodySide.BOTH)
        val asked = sitesOf(site, side)
        val female = store.sex == Sex.FEMALE
        val ref = BodyReference.cm(site, if (female) 1f else 0f).toFloat()
        val usual = (if (female) SizeStatistics.female else SizeStatistics.male).getValue(site)
        val range = if (site == MeasurementSite.HEIGHT) AxisRange(HEIGHT_SHORT, ref, HEIGHT_TALL, usual, 1.2f)
        else AxisRange(ref * BodyRig.smallest.getValue(SizeStatistics.tape.getValue(site)), ref, SizeStatistics.natural.getValue(site).let { if (female) it.second else it.first }, usual, 1.3f)
        val reach = if (site == MeasurementSite.HEIGHT) HEIGHT_LOW..HEIGHT_HIGH else range.low..maxOf(range.low, asked.minOf { balance.mostCm(it) })
        // what lies in a tape sets the least it can be; a hair above the end of the slider is still its end
        val least = asked.maxOfOrNull { balance.leastCm(it) ?: 0f }?.takeIf { it > range.low * 1.04f } ?: range.low
        return axis(
            "size-${site.name}", SizeStatistics.name.getValue(site), "", "", "", range, balance.cm(both.first()), balance.cm(both.last()), side,
            "cm", 0.5f, asked.any { store.isSet(it) }, { it }, ::tenths, { "${tenths(it)} cm" },
            write = { c, s, v -> now().let { at -> c.copy(sizes = c.sizes + sitesOf(site, s).associateWith { store.tapeOf(it, v.toDouble(), at, c) }) } },
            clear = { c -> c.copy(sizes = c.sizes - asked.toSet()) },
            reach = reach, limits = (if (least > range.low) least else reach.start)..reach.endInclusive,
            beyond = { v -> push("size-${site.name}-$side") { balance.demand(asked, v, now()) } }
        )
    }

    private fun growth(stem: String, side: BodySide, group: String = ""): SliderAxis {
        val own = store.custom.growth
        fun keys(s: BodySide) = when (s) { BodySide.BOTH -> listOf(stem, stem + LEFT, stem + RIGHT); BodySide.LEFT -> listOf(stem + LEFT); BodySide.RIGHT -> listOf(stem + RIGHT) }
        val most = minOf(balance.state?.most?.get(stem + LEFT) ?: GROWTH_HIGH, BodyCustom.LARGEST_MUSCLE)
        // a muscle nobody set shows the size it has to make up the tape
        fun size(part: String): Float = (own[part] ?: own[stem])?.coerceAtMost(most) ?: balance.amount(stem, part)
        return axis(
            "growth-$stem", SizeStatistics.muscle(stem), SizeStatistics.term(stem), "Wasted", "Far beyond trained", AxisRange(0.5f, 1f, minOf(most, GROWTH_HIGH), 0.75f..1.5f, 1.2f),
            size(stem + LEFT), size(stem + RIGHT), side, "%", 0.025f, keys(side).any { it in own }, { 1f + it / 200f }, ::percent, { "${percent(it)} %" }, reach = 0.5f..most,
            write = { c, s, v -> c.copy(growth = (if (s == BodySide.BOTH) c.growth - keys(s).toSet() else c.growth) + (keys(s).first() to v)) },
            clear = { c -> c.copy(growth = c.growth - keys(side).toSet()) }, group = group
        )
    }

    private fun form(f: MuscleForm, side: BodySide): SliderAxis {
        val own = store.custom.forms
        val changed = when (side) { BodySide.BOTH -> f in own.values || f in own.left || f in own.right; BodySide.LEFT -> f in own.left; BodySide.RIGHT -> f in own.right }
        fun hundred(v: Float) = signed((v * 100f).roundToInt())
        return axis(
            "form-${f.name}", SizeStatistics.form(f), "${f.muscle}: ${f.term.replaceFirstChar { it.lowercase() }}", f.less, f.more, AxisRange(-1f, 0f, 1f),
            own.value(f, true), own.value(f, false), side, "", 0.01f, changed, { it / 100f }, ::hundred, ::hundred,
            // back at the middle is as good as never set
            write = { c, s, v -> c.copy(forms = if (s != BodySide.BOTH) c.forms.with(f, s == BodySide.LEFT, v) else if (v == 0f) c.forms.without(f, s) else c.forms.with(f, v)) },
            clear = { c -> c.copy(forms = c.forms.without(f, side)) }
        )
    }

    private fun bone(a: SkeletalAxis, asked: BodySide): SliderAxis {
        val own = store.custom.skeleton
        // what nobody set shows the value the app gave it, such as joints that follow big muscles
        val shown = ResolvedSkeleton(balance.state?.skeleton ?: store.shape.skeleton)
        val side = if (a.sided) asked else BodySide.BOTH
        val changed = when (side) { BodySide.BOTH -> a in own.values || a in own.left || a in own.right; BodySide.LEFT -> a in own.left; BodySide.RIGHT -> a in own.right }
        val ratio = a.unit == AxisUnit.RATIO
        // the clavicles are told as the breadth of the shoulders they make
        val wide = a == SkeletalAxis.CLAVICLE_LENGTH
        val sex = if (store.sex == Sex.FEMALE) 1f else 0f
        fun breadth(length: Float) = BodyReference.shoulders(sex, store.cm(MeasurementSite.HEIGHT).toFloat(), length, store.custom.keepProportions)
        val unit = if (wide) "cm" else when (a.unit) { AxisUnit.RATIO -> "%"; AxisUnit.DEGREES -> "°"; AxisUnit.MILLIMETRES -> "mm" }
        fun number(v: Float) = if (wide) tenths(breadth(v)) else if (ratio) "${(v * 100f).roundToInt()}" else signed(v.roundToInt())
        return axis(
            "bone-${a.name}", SizeStatistics.bone(a), if (wide) "Biacromial breadth on a resting chest" else a.term, "", "", AxisRange(a.low, a.neutral, a.high, a.usualLow..a.usualHigh),
            shown[a, true], shown[a, false], side, unit, if (wide) 0.005f else if (ratio) 0.01f else 1f, changed,
            { if (wide) (it - breadth(0f)) / (breadth(1f) - breadth(0f)) else if (ratio) it / 100f else it }, ::number, { if (unit == "°") "${number(it)}°" else "${number(it)} $unit" },
            write = { c, s, v -> c.copy(skeleton = if (s == BodySide.BOTH) c.skeleton.with(a, v) else c.skeleton.with(a, s == BodySide.LEFT, v)) },
            clear = { c -> c.copy(skeleton = c.skeleton.without(a, side)) },
            limits = when (side) { BodySide.LEFT -> shown.limits(a, true); BodySide.RIGHT -> shown.limits(a, false); BodySide.BOTH -> shown.limits(a, true, alone = false) },
            beyond = { v -> push("bone-${a.name}-$side") { boneDemand(a, side, v, ::number, unit) } }
        )
    }

    /** What has to change for a bone to reach [value] next to the ones it is joined to. */
    private fun boneDemand(a: SkeletalAxis, side: BodySide, value: Float, number: (Float) -> String, unit: String): Demand {
        val was = ResolvedSkeleton(balance.state?.skeleton ?: store.shape.skeleton)
        val sides = if (side == BodySide.BOTH) listOf(true, false) else listOf(side == BodySide.LEFT)
        fun put(s: SkeletonShape, b: SkeletalAxis, left: Boolean, v: Float) = if (side == BodySide.BOTH || !b.sided) s.with(b, v) else s.with(b, left, v)
        var skeleton = store.custom.skeleton
        val others = ArrayList<Concession>()
        // the others are told in percent beside shoulders in centimetres
        val told = if (a == SkeletalAxis.CLAVICLE_LENGTH) { v: Float -> "${(v * 100f).roundToInt()}" } else number
        val sort = if (a == SkeletalAxis.CLAVICLE_LENGTH) "%" else unit
        for (left in sides) {
            skeleton = put(skeleton, a, left, value)
            for ((b, onLeft, v) in was.room(a, left, value, side != BodySide.BOTH)) {
                skeleton = put(skeleton, b, onLeft, v)
                val prefix = if (side == BodySide.BOTH || !b.sided) "" else if (onLeft) "Left " else "Right "
                val name = SizeStatistics.bone(b).let { if (prefix.isEmpty()) it else prefix + it.replaceFirstChar { c -> c.lowercase() } }
                if (others.none { it.name == name }) others.add(Concession(name, "${told(was[b, onLeft])} $sort", "${told(v)} $sort"))
            }
        }
        return Demand("${SizeStatistics.bone(a)} at ${number(value)} $unit", others, store.custom.copy(skeleton = skeleton))
    }

    private fun lines(): List<SliderAxis> {
        val abs = store.custom.abs ?: AbChoice()
        val normal = AbChoice(count = abs.count)
        val n = AbAnatomy.places(abs.count).size
        fun line(
            id: String, label: String, less: String, more: String, range: AxisRange, value: Float, unit: String, step: Float, changed: Boolean,
            scale: (Float) -> Float, number: (Float) -> String, neutral: Float, put: (AbChoice, Float) -> AbChoice
        ) = axis(
            id, label, "", less, more, range, value, value, BodySide.BOTH, unit, step, changed, scale, number, { if (unit.isEmpty()) number(it) else "${number(it)} $unit" },
            write = { c, _, v -> put(c.abs ?: AbChoice(), v).let { a -> c.copy(abs = a.takeIf { it.settled() != AbChoice() }) } },
            clear = { c -> put(c.abs ?: AbChoice(), neutral).let { a -> c.copy(abs = a.takeIf { it.settled() != AbChoice() }) } }
        )
        val out = ArrayList<SliderAxis>()
        for (i in 0 until n) {
            val v = abs.placement.getOrNull(i) ?: 0f
            out.add(line("line-$i", "Line ${i + 1}", "Higher", "Lower", AxisRange(-1f, 0f, 1f), v, "", 0.01f, v != 0f, { it / 100f }, { signed((it * 100f).roundToInt()) }, 0f) { a, x ->
                a.copy(placement = List(n) { k -> if (k == i) x else a.placement.getOrNull(k) ?: 0f })
            })
        }
        if (n > 0) {
            val gap = AbAnatomy.gap
            out.add(line("line-gap", "Gap", "Thin line", "Wide band", AxisRange(gap.start * 1000f, normal.gap * 1000f, gap.endInclusive * 1000f), abs.gap * 1000f, "mm", 0.1f, abs.gap != normal.gap, { it }, ::tenths, normal.gap * 1000f) { a, x -> a.copy(gap = x / 1000f) })
            out.add(line("line-offset", "Left or right higher", "Right higher", "Left higher", AxisRange(-14f, 0f, 14f), abs.offset * 1000f, "mm", 1f, abs.offset != 0f, { it }, { signed(it.roundToInt()) }, 0f) { a, x -> a.copy(offset = x / 1000f) })
        }
        out.add(line("line-depth", "Definition", "Flat", "Deep cuts", AxisRange(0.2f, 1f, 1.8f), abs.definition, "%", 0.02f, abs.definition != 1f, { it / 100f }, { "${(it * 100f).roundToInt()}" }, 1f) { a, x -> a.copy(definition = x) })
        return out
    }

    /** Changes the number of lines and puts them where they usually lie. */
    fun lineCount(count: Int) {
        store.edit(store.custom.copy(abs = (store.custom.abs ?: AbChoice()).copy(count = count, placement = emptyList())))
        store.commit()
    }

    internal companion object {
        private const val SAME_TRY_MS = 500L
        const val LEFT = "_left"
        const val RIGHT = "_right"
        const val HEIGHT_LOW = 140f
        const val HEIGHT_HIGH = 230f
        private const val HEIGHT_SHORT = 140f
        private const val HEIGHT_TALL = 215f

        /** Where the sliders end: what the best trained come to, what is found at the far ends of an outline and of a place of fat, and the bust from nearly flat to very large. */
        private const val GROWTH_HIGH = 1.8f
        private const val FORM_HIGH = 1f
        private const val FAT_HIGH = 2f
        private const val BUST_LEAST = 0.08f
        private const val BUST_MOST = 1.5f

        fun percent(v: Float): String = signed(((v - 1f) * 200f).roundToInt())

        fun signed(v: Int): String = if (v > 0) "+$v" else if (v < 0) "−${-v}" else "0"

        fun tenths(v: Float): String {
            val t = (v * 10f).roundToInt()
            return if (t % 10 == 0) "${t / 10}" else "${t / 10}.${abs(t % 10)}"
        }
    }
}

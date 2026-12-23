package com.ashrdev.aznd.ui.body.shape

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.body3d.AbAnatomy
import com.ashrdev.aznd.ui.body3d.AxisUnit
import com.ashrdev.aznd.ui.body3d.BodyParts
import com.ashrdev.aznd.ui.body3d.BodyReference
import com.ashrdev.aznd.ui.body3d.BodyRig
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.MuscleForm
import com.ashrdev.aznd.ui.body3d.MuscleFormShape
import com.ashrdev.aznd.ui.body3d.SkeletalAxis
import com.ashrdev.aznd.ui.body3d.SkeletalRegion
import com.ashrdev.aznd.ui.body3d.SkeletonShape
import com.ashrdev.aznd.ui.common.sliders.AxisRange
import com.ashrdev.aznd.ui.common.sliders.SliderAxis
import kotlin.math.abs
import kotlin.math.roundToInt

/** The two sides a value can be set for. */
enum class BodySide(val label: String) { BOTH("Both"), LEFT("Left"), RIGHT("Right") }

/** What can be set on a part of the body. */
enum class ControlKind(val label: String) { SIZE("Size"), LINES("Lines"), INSERTIONS("Insertions"), FULLNESS("Shape"), BONES("Bones") }

/** A part of the body as the Body screen divides it, with the view that shows it best and what belongs to it. [stems] are the muscles, [growth] those of them with a size of their own. */
enum class BodyArea(
    val label: String,
    val yaw: Float,
    val zoom: Float,
    val focus: Float,
    val sites: List<MeasurementSite>,
    val growth: List<String>,
    val stems: List<String>,
    val regions: List<SkeletalRegion>
) {
    WHOLE("Whole body", 0f, 1f, 0.5f, listOf(MeasurementSite.HEIGHT, MeasurementSite.NECK, MeasurementSite.CHEST, MeasurementSite.BICEP_LEFT, MeasurementSite.FOREARM_LEFT, MeasurementSite.WAIST, MeasurementSite.HIPS, MeasurementSite.THIGH_LEFT, MeasurementSite.CALF_LEFT), emptyList(), emptyList(), emptyList()),
    NECK("Neck and traps", 180f, 2.6f, 0.84f, listOf(MeasurementSite.NECK), listOf("trapezius", "sternocleidomastoid"), listOf("trapezius", "sternocleidomastoid", "splenius", "scalenes", "deep_neck", "levator_scapulae"), listOf(SkeletalRegion.SKULL, SkeletalRegion.CERVICAL_SPINE)),
    SHOULDERS("Shoulders", 25f, 2.4f, 0.78f, emptyList(), listOf("deltoid", "rotator_cuff"), listOf("deltoid", "rotator_cuff"), listOf(SkeletalRegion.PECTORAL_GIRDLE)),
    CHEST("Chest", 0f, 2.3f, 0.73f, listOf(MeasurementSite.CHEST), listOf("pectoralis_major", "serratus_anterior"), listOf("pectoralis_major", "pectoralis_minor", "serratus_anterior"), listOf(SkeletalRegion.THORAX)),
    BACK("Back", 180f, 2f, 0.7f, emptyList(), listOf("latissimus_dorsi", "teres_major", "rhomboids", "erector_spinae"), listOf("latissimus_dorsi", "teres_major", "rhomboids", "erector_spinae", "trapezius", "quadratus_lumborum"), listOf(SkeletalRegion.LUMBAR_SPINE)),
    CORE("Abs and waist", 0f, 2.3f, 0.64f, listOf(MeasurementSite.WAIST), listOf("rectus_abdominis", "abdominal_obliques"), listOf("rectus_abdominis", "abdominal_obliques", "transversus_abdominis"), emptyList()),
    UPPER_ARMS("Upper arms", 20f, 2f, 0.7f, listOf(MeasurementSite.BICEP_LEFT), listOf("biceps_brachii", "brachialis", "triceps_brachii"), listOf("biceps_brachii", "brachialis", "triceps_brachii", "coracobrachialis"), listOf(SkeletalRegion.ARM)),
    FOREARMS("Forearms and hands", 0f, 1.9f, 0.54f, listOf(MeasurementSite.FOREARM_LEFT), listOf("brachioradialis", "forearm_extensors", "wrist_flexors", "finger_flexors"), listOf("brachioradialis", "forearm_extensors", "wrist_flexors", "finger_flexors", "pronator_teres", "supinator", "anconeus", "thenar_muscles", "hypothenar_muscles", "adductor_pollicis", "interossei", "lumbricals"), listOf(SkeletalRegion.FOREARM, SkeletalRegion.HAND)),
    HIPS("Glutes and hips", 180f, 2.3f, 0.53f, listOf(MeasurementSite.HIPS), listOf("gluteus_maximus", "gluteus_medius_minimus", "tensor_fasciae_latae"), listOf("gluteus_maximus", "gluteus_medius_minimus", "tensor_fasciae_latae", "deep_hip_rotators", "iliopsoas"), listOf(SkeletalRegion.PELVIS)),
    THIGHS("Thighs", 15f, 2f, 0.4f, listOf(MeasurementSite.THIGH_LEFT), listOf("quadriceps", "hamstrings", "adductors", "sartorius"), listOf("quadriceps", "hamstrings", "adductors", "sartorius"), listOf(SkeletalRegion.THIGH)),
    LOWER_LEGS("Calves and feet", 160f, 2f, 0.17f, listOf(MeasurementSite.CALF_LEFT), listOf("gastrocnemius", "soleus", "tibialis_anterior", "fibularis"), listOf("gastrocnemius", "soleus", "tibialis_anterior", "fibularis", "toe_extensors", "deep_posterior_leg", "foot_intrinsics"), listOf(SkeletalRegion.LEG, SkeletalRegion.FOOT));

    private val forms: List<MuscleForm> get() = MuscleForm.entries.filter { areaOf(it) == this }

    internal val axes: List<SkeletalAxis> get() = SkeletalAxis.entries.filter { a ->
        if (a == SkeletalAxis.THORACIC_LENGTH || a == SkeletalAxis.THORACIC_KYPHOSIS) this == BACK else a.region in regions
    }

    /** The trapezius has one value of each sort, which do not earn a page each. */
    internal fun forms(kind: ControlKind): List<MuscleForm> = when {
        this == NECK -> if (kind == ControlKind.FULLNESS) forms else emptyList()
        kind == ControlKind.INSERTIONS -> forms.filter { it.innate }
        kind == ControlKind.FULLNESS -> forms.filter { !it.innate }
        else -> emptyList()
    }

    val kinds: List<ControlKind> get() = ControlKind.entries.filter { k ->
        when (k) {
            ControlKind.SIZE -> true
            ControlKind.INSERTIONS -> this == WHOLE || forms(k).isNotEmpty()
            ControlKind.FULLNESS -> forms(k).isNotEmpty()
            ControlKind.LINES -> this == CORE
            ControlKind.BONES -> axes.isNotEmpty()
        }
    }

    /** Whether anything of [kind] differs between the sides. */
    fun sided(kind: ControlKind): Boolean = when (kind) {
        ControlKind.SIZE, ControlKind.FULLNESS -> true
        ControlKind.INSERTIONS -> this != WHOLE
        ControlKind.LINES -> false
        ControlKind.BONES -> axes.any { it.sided }
    }

    companion object {
        private fun areaOf(f: MuscleForm): BodyArea = when (f.muscle) {
            "Biceps brachii", "Brachialis", "Triceps brachii" -> UPPER_ARMS
            "Forearm", "Brachioradialis", "Wrist flexors", "Forearm extensors" -> FOREARMS
            "Deltoid" -> SHOULDERS
            "Pectoralis major", "Serratus anterior" -> CHEST
            "Trapezius" -> if (f == MuscleForm.TRAPEZIUS_SLOPE || f == MuscleForm.TRAPEZIUS_PEAK) NECK else BACK
            "Latissimus dorsi", "Teres major", "Erector spinae" -> BACK
            "External oblique" -> CORE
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

/** How far down the bellies of the muscles reach, for the whole body or one area: the forms that say so, all moved together. */
enum class InsertionPreset(val label: String, val value: Float) {
    SHORT("Short bellies", -0.8f), AVERAGE("Average", 0f), LONG("Long bellies", 0.8f);

    companion object {
        private val ends = listOf(
            MuscleForm.BICEPS_DISTAL, MuscleForm.TRICEPS_DISTAL, MuscleForm.TRICEPS_MEDIAL_HEAD, MuscleForm.FOREARM_DISTAL, MuscleForm.BRACHIORADIALIS_ORIGIN,
            MuscleForm.DELTOID_INSERTION, MuscleForm.PECTORAL_MEDIAL, MuscleForm.PECTORAL_LATERAL, MuscleForm.TRAPEZIUS_LOWER, MuscleForm.LATISSIMUS_LOWER,
            MuscleForm.OBLIQUE_LOWER, MuscleForm.VASTUS_MEDIALIS_DISTAL, MuscleForm.RECTUS_FEMORIS_DISTAL, MuscleForm.HAMSTRING_DISTAL,
            MuscleForm.GASTROCNEMIUS_DISTAL, MuscleForm.SOLEUS_DISTAL, MuscleForm.TIBIALIS_ANTERIOR_DISTAL
        )

        fun endsOf(area: BodyArea): List<MuscleForm> = if (area == BodyArea.WHOLE) ends else area.forms(ControlKind.INSERTIONS).filter { it in ends }

        private fun innate(area: BodyArea): List<MuscleForm> =
            if (area == BodyArea.WHOLE) MuscleForm.entries.filter { it.innate && it != MuscleForm.TRAPEZIUS_PEAK } else area.forms(ControlKind.INSERTIONS)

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
class BodyControls(private val now: () -> Long) {
    private val store = BodyShapeStore

    fun axes(area: BodyArea, kind: ControlKind, side: BodySide): List<SliderAxis> = when (kind) {
        ControlKind.SIZE -> area.sites.map { size(it, side) } + area.growth.map { growth(it, side) }
        ControlKind.INSERTIONS, ControlKind.FULLNESS -> area.forms(kind).map { form(it, side) }
        ControlKind.BONES -> area.axes.map { bone(it, side) }
        ControlKind.LINES -> lines()
    }

    /** Whether anything of [area] was changed. */
    fun changed(area: BodyArea): Boolean = area.kinds.any { k -> axes(area, k, BodySide.BOTH).any { it.changed } } || (area == BodyArea.CORE && store.custom.abs != null)

    fun reset(area: BodyArea) {
        for (k in area.kinds) for (a in axes(area, k, BodySide.BOTH)) if (a.changed) a.onReset()
        if (area == BodyArea.WHOLE) store.edit(InsertionPreset.AVERAGE.applied(area, store.custom))
        if (area == BodyArea.CORE) store.edit(store.custom.copy(abs = null))
        store.commit()
    }

    private fun edit(f: (BodyCustom) -> BodyCustom) = store.edit(f(store.custom))

    private fun axis(
        id: String, label: String, short: String, less: String, more: String, range: AxisRange, value: Float, text: String, changed: Boolean, step: Float,
        set: (Float) -> Unit, clear: () -> Unit
    ) = SliderAxis(
        id = id, label = label, short = short, position = range.position(value), text = text, less = less, more = more,
        usual = range.usual?.let { range.position(it.start)..range.position(it.endInclusive) },
        changed = changed,
        onChange = { p ->
            // the middle holds a little, so that it can be found again
            val q = if (abs(p - 0.5f) < 0.012f) 0.5f else p
            set((range.value(q) / step).roundToInt() * step)
        },
        onNudge = { d -> set((value + d * step).coerceIn(range.low, range.high)); store.commit() },
        onReset = { clear(); store.commit() },
        onDone = { store.commit() }
    )

    private fun size(site: MeasurementSite, side: BodySide): SliderAxis {
        val all = sitesOf(site, side)
        val female = store.sex == Sex.FEMALE
        val ref = BodyReference.cm(site, if (female) 1f else 0f).toFloat()
        val usual = (if (female) SizeStatistics.female else SizeStatistics.male).getValue(site)
        val range = if (site == MeasurementSite.HEIGHT) AxisRange(HEIGHT_LOW, ref, HEIGHT_HIGH, usual, 1.2f)
        else AxisRange(ref * BodyRig.SMALLEST_FRAME, ref, ref * BodyRig.largest.getValue(SizeStatistics.tape.getValue(site)), usual, 1.5f)
        val value = all.map { store.cm(it) }.average().toFloat()
        val name = SizeStatistics.name.getValue(site)
        return axis(
            "size-${site.name}", name, name, "", "", range, value, "${tenths(value)} cm", all.any { store.isSet(it) }, 0.5f,
            set = { v -> val at = now(); edit { c -> c.copy(sizes = c.sizes + all.associateWith { TapeValue(v.toDouble(), at) }) } },
            clear = { edit { c -> c.copy(sizes = c.sizes - all.toSet()) } }
        )
    }

    private fun growth(stem: String, side: BodySide): SliderAxis {
        val keys = when (side) { BodySide.BOTH -> listOf(stem); BodySide.LEFT -> listOf(stem + LEFT); BodySide.RIGHT -> listOf(stem + RIGHT) }
        val own = store.custom.growth
        val set = if (side == BodySide.BOTH) listOf(stem, stem + LEFT, stem + RIGHT).any { it in own } else keys[0] in own
        val value = when {
            side != BodySide.BOTH -> own[keys[0]] ?: own[stem] ?: 1f
            stem + LEFT in own || stem + RIGHT in own -> ((own[stem + LEFT] ?: own[stem] ?: 1f) + (own[stem + RIGHT] ?: own[stem] ?: 1f)) / 2f
            else -> own[stem] ?: 1f
        }
        val name = SizeStatistics.muscle(stem)
        val text = if (!set && value == 1f && stem in BodyRig.core) "Auto" else signed(((value - 1f) * 200f).roundToInt()) + " %"
        return axis(
            "growth-$stem", name, name, "Wasted", "Far beyond trained", AxisRange(0.5f, 1f, 2.7f, 0.75f..1.5f, 1.4f), value, text, set, 0.025f,
            set = { v -> edit { c -> c.copy(growth = (if (side == BodySide.BOTH) c.growth - (stem + LEFT) - (stem + RIGHT) else c.growth) + (keys[0] to v)) } },
            clear = { edit { c -> c.copy(growth = if (side == BodySide.BOTH) c.growth - stem - (stem + LEFT) - (stem + RIGHT) else c.growth - keys[0]) } }
        )
    }

    private fun form(f: MuscleForm, side: BodySide): SliderAxis {
        val own = store.custom.forms
        val value = when (side) {
            BodySide.BOTH -> (own.value(f, true) + own.value(f, false)) / 2f
            else -> own.value(f, side == BodySide.LEFT)
        }
        val set = when (side) { BodySide.BOTH -> f in own.values || f in own.left || f in own.right; BodySide.LEFT -> f in own.left; BodySide.RIGHT -> f in own.right }
        val term = plain(f.term)
        return axis(
            "form-${f.name}", "${f.muscle}: ${term.replaceFirstChar { it.lowercase() }}", "${f.muscle.substringBefore(" ")}\n$term", f.less, f.more, AxisRange(-1f, 0f, 1f), value,
            signed((value * 100f).roundToInt()), set, 0.01f,
            set = { v -> edit { c -> c.copy(forms = if (side == BodySide.BOTH) c.forms.with(f, v) else c.forms.with(f, side == BodySide.LEFT, v)) } },
            clear = { edit { c -> c.copy(forms = c.forms.without(f, side)) } }
        )
    }

    private fun bone(a: SkeletalAxis, side: BodySide): SliderAxis {
        val own = store.custom.skeleton
        // what nobody set shows the value the app gave it, such as joints that follow big muscles
        val shown: SkeletonShape = store.shape.skeleton
        fun at(left: Boolean) = (if (left) shown.left[a] else shown.right[a]) ?: shown.values[a] ?: a.neutral
        val value = if (side == BodySide.BOTH || !a.sided) (at(true) + at(false)) / 2f else at(side == BodySide.LEFT)
        val s = if (a.sided) side else BodySide.BOTH
        val set = when (s) { BodySide.BOTH -> a in own.values || a in own.left || a in own.right; BodySide.LEFT -> a in own.left; BodySide.RIGHT -> a in own.right }
        val text = when (a.unit) {
            AxisUnit.RATIO -> "${(value * 100f).roundToInt()} %"
            AxisUnit.DEGREES -> "${signed(value.roundToInt())}°"
            else -> "${signed(value.roundToInt())} mm"
        }
        return axis(
            "bone-${a.name}", a.term, SizeStatistics.bone(a), "", "", AxisRange(a.low, a.neutral, a.high, a.usualLow..a.usualHigh), value, text, set, if (a.unit == AxisUnit.RATIO) 0.01f else 0.5f,
            set = { v -> edit { c -> c.copy(skeleton = if (s == BodySide.BOTH) c.skeleton.with(a, v) else c.skeleton.with(a, s == BodySide.LEFT, v)) } },
            clear = { edit { c -> c.copy(skeleton = c.skeleton.without(a, s)) } }
        )
    }

    private fun lines(): List<SliderAxis> {
        val abs = store.custom.abs ?: AbChoice()
        val normal = AbChoice(count = abs.count)
        fun put(a: AbChoice) = edit { it.copy(abs = a) }
        val out = ArrayList<SliderAxis>()
        val n = AbAnatomy.places(abs.count).size
        for (i in 0 until n) {
            val v = abs.placement.getOrNull(i) ?: 0f
            fun with(x: Float) = put(abs.copy(placement = List(n) { k -> if (k == i) x else abs.placement.getOrNull(k) ?: 0f }))
            out.add(axis("line-$i", "Line ${i + 1}", "Line ${i + 1}", "Higher", "Lower", AxisRange(-1f, 0f, 1f), v, signed((v * 100f).roundToInt()), v != 0f, 0.01f, ::with) { with(0f) })
        }
        if (n > 0) {
            val gap = AbAnatomy.gap
            out.add(axis("line-gap", "Gap", "Gap", "Thin line", "Wide band", AxisRange(gap.start * 1000f, normal.gap * 1000f, gap.endInclusive * 1000f), abs.gap * 1000f, "${tenths(abs.gap * 1000f)} mm", abs.gap != normal.gap, 0.1f,
                { put(abs.copy(gap = it / 1000f)) }) { put(abs.copy(gap = normal.gap)) })
            out.add(axis("line-offset", "Left against right", "Left / right", "Left lower", "Left higher", AxisRange(-14f, 0f, 14f), abs.offset * 1000f, "${signed((abs.offset * 1000f).roundToInt())} mm", abs.offset != 0f, 0.5f,
                { put(abs.copy(offset = it / 1000f)) }) { put(abs.copy(offset = 0f)) })
        }
        out.add(axis("line-depth", "Definition", "Definition", "Flat", "Deep cuts", AxisRange(0.2f, 1f, 1.8f), abs.definition, "${(abs.definition * 100f).roundToInt()} %", abs.definition != 1f, 0.02f,
            { put(abs.copy(definition = it)) }) { put(abs.copy(definition = 1f)) })
        return out
    }

    /** Changes the number of lines and puts them where they usually lie. */
    fun lineCount(count: Int) {
        store.edit(store.custom.copy(abs = (store.custom.abs ?: AbChoice()).copy(count = count, placement = emptyList())))
        store.commit()
    }

    private companion object {
        const val LEFT = "_left"
        const val RIGHT = "_right"
        const val HEIGHT_LOW = 140f
        const val HEIGHT_HIGH = 215f

        fun signed(v: Int): String = if (v > 0) "+$v" else if (v < 0) "−${-v}" else "0"

        fun tenths(v: Float): String {
            val t = (v * 10f).roundToInt()
            return if (t % 10 == 0) "${t / 10}" else "${t / 10}.${abs(t % 10)}"
        }

        /** The anatomical terms for where a belly ends, said shorter. */
        fun plain(term: String): String = when {
            term.contains("usculotendinous junction") -> "Belly end"
            term == "Inferior extent of the belly" -> "Lower end"
            term == "Lower muscular border" -> "Lower border"
            else -> term
        }
    }
}

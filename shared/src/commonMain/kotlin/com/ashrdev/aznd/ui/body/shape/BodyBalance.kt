package com.ashrdev.aznd.ui.body.shape

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.body3d.BodyProportions
import com.ashrdev.aznd.ui.body3d.BodyReference
import com.ashrdev.aznd.ui.body3d.BodyRig
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyState
import com.ashrdev.aznd.ui.body3d.FatReport
import com.ashrdev.aznd.ui.body3d.gpu.BodyFigures
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

/** Something else that has to give way for a value: [name] would go from [from] to [to]. */
internal class Concession(val name: String, val from: String, val to: String)

/** A value past its limit and what it takes: [custom] are the settings with everything in [others] moved out of the way as little as possible. */
internal class Demand(val title: String, val others: List<Concession>, val custom: BodyCustom)

/**
 * How the values on the Body screen hang together. Muscles have the size they were given and a tape cannot be smaller than what lies in it, so one value may
 * hold another: [state] is what the body really comes to, [smallest] the least every tape on show can be while the rest stays, and [demand] what would have to
 * give way for less.
 */
@Stable
internal class BodyBalance {
    private val store = BodyShapeStore

    var state by mutableStateOf<BodyState?>(null)
        private set

    /** What the fat comes to; worked out while [followFat] runs. */
    var fat by mutableStateOf<FatReport?>(null)
        private set

    suspend fun followFat() {
        snapshotFlow { store.shape to store.cover.fat }.conflate().collect { (shape, wanted) -> fat = BodyFigures.skin(shape, wanted).report }
    }

    /** By site of the model, in the unit of the girths of [BodyShape]. */
    var smallest by mutableStateOf(emptyMap<String, Float>())
        private set

    /** What was asked of the tapes when [state] was worked out. */
    private var askedThen: Map<MeasurementSite, Double> = emptyMap()
    private val known = HashMap<String, Pair<BodyShape, Float>>()

    /** Keeps up with the shape for as long as it runs; [shown] are the tapes on the screen. */
    suspend fun follow(shown: () -> List<MeasurementSite>) {
        snapshotFlow { store.shape to shown() }.conflate().collect { (shape, shownNow) ->
            val asked = BodyShape.siteOf.keys.filter { store.isKnown(it) }.associateWith { store.cm(it) }
            state = BodyFigures.onDraft { it.state(shape) }
            askedThen = asked
            // the limits take longer and wait until nothing moves
            delay(REST_MS)
            for (tape in shownNow) {
                val site = BodyShape.siteOf[tape] ?: continue
                val rest = shape.withTape(site, 0f)
                if (known[site]?.first == rest) continue
                // a newer shape goes first
                if (store.shape != shape) return@collect
                val least = BodyFigures.onDraft { it.smallest(shape, site) }
                known[site] = rest to least
                smallest = smallest + (site to least)
            }
        }
    }

    private fun unit(site: MeasurementSite): Float {
        val sex = if (store.sex == Sex.FEMALE) 1f else 0f
        return BodyReference.unit(site, sex, store.cm(MeasurementSite.HEIGHT).toFloat(), store.custom.skeleton, store.custom.keepProportions)
    }

    /** [read] for [site], or the larger of both sides while they are set alike: the model is not the same to the millimetre on both. */
    private fun paired(site: MeasurementSite, read: (MeasurementSite) -> Float?): Float? {
        val own = read(site)
        val other = PAIRS[site] ?: return own
        if (!alike(store.custom) || store.isKnown(site) != store.isKnown(other) || store.cm(site) != store.cm(other)) return own
        return maxOf(own ?: return null, read(other) ?: own)
    }

    private fun alike(c: BodyCustom): Boolean =
        c.growth.keys.none { it.endsWith("_left") || it.endsWith("_right") } && c.forms.left.isEmpty() && c.forms.right.isEmpty() && c.skeleton.left.isEmpty() && c.skeleton.right.isEmpty()

    /** The least [site] can be now, in centimetres, or null while it is not known. */
    fun leastCm(site: MeasurementSite): Float? = paired(site, ::least)

    /** The most [site] can be beside the others, in centimetres. */
    fun mostCm(site: MeasurementSite): Float = store.cover.outside(site, BodyProportions.most(BodyShape.siteOf.getValue(site), store.shape.copy(free = BodyShape.siteOf.filter { !store.isKnown(it.key) }.values.toSet())), unit(site))

    private fun least(site: MeasurementSite): Float? = smallest[BodyShape.siteOf[site]]?.let { store.cover.outside(site, it, unit(site)) }

    /** What the tape of [site] says: the value asked for if there is room for it, or what the muscles make it. */
    fun cm(site: MeasurementSite): Float = paired(site, ::real) ?: store.cm(site).toFloat()

    private fun real(site: MeasurementSite): Float {
        val asked = store.cm(site)
        if (site == MeasurementSite.HEIGHT) return asked.toFloat()
        val real = state?.tapes?.get(BodyShape.siteOf[site])?.let { store.cover.outside(site, it, unit(site)) }
        if (!store.isKnown(site)) return real?.let { (it * 2f).roundToInt() / 2f } ?: asked.toFloat()
        // a value that has just been moved is not worked out yet
        val forced = if (real != null && askedThen[site] == asked && real > asked * 1.006) real else 0f
        return maxOf(asked.toFloat(), least(site) ?: 0f, forced)
    }

    /** The size the muscle [part], one side of [stem], has to make up its tape; the same for both sides while they are set alike. */
    fun amount(stem: String, part: String): Float {
        val all = state?.amounts ?: return 1f
        val own = all[part] ?: return 1f
        return if (alike(store.custom)) ((all[stem + "_left"] ?: own) + (all[stem + "_right"] ?: own)) / 2f else own
    }

    /** What has to give way for the tapes [sites] to come down to [cm]; nothing when they are held by none of the values that were set. */
    suspend fun demand(sites: List<MeasurementSite>, cm: Float, now: Long): Demand {
        val before = store.custom
        val own = sites.toSet()
        suspend fun least(c: BodyCustom): Float {
            val shape = store.shapeOf(c)
            // two sides that are set alike have the same limit
            val cover = store.coverOf(c)
            return (if (alike(c)) sites.take(1) else sites).maxOf { s -> cover.outside(s, BodyFigures.onDraft { it.smallest(shape, BodyShape.siteOf.getValue(s)) }, unit(s)) }
        }
        fun lowest(s: MeasurementSite) = store.cover.outside(s, BodyRig.smallest.getValue(plain(s)), BodyReference.cm(s, if (store.sex == Sex.FEMALE) 1f else 0f).toFloat()).toDouble()
        fun eased(c: BodyCustom, muscles: Collection<String>, tapes: Collection<MeasurementSite>, share: Float): BodyCustom = c.copy(
            growth = c.growth + muscles.associateWith { k -> (floor((WASTED + (c.growth.getValue(k) - WASTED) * share) / GROWTH_STEP) * GROWTH_STEP).coerceAtLeast(WASTED) },
            sizes = c.sizes + tapes.associateWith { s -> store.tapeOf(s, floor((lowest(s) + (store.cm(s, c) - lowest(s)) * share) * 2.0) / 2.0, now, c) }
        )
        val held = least(before)
        val lying = BodyFigures.onDraft { d -> sites.flatMap { d.lyingIn(BodyShape.siteOf.getValue(it)) }.toSet() }
        val beside = sites.flatMap { BodyRig.beside.getValue(plain(it)) }.toSet()
        val muscles = before.growth.keys.filter { it.removeSuffix("_left").removeSuffix("_right") in lying && least(eased(before, listOf(it), emptyList(), 0f)) < held - HOLDS }
        val tapes = BodyShape.siteOf.keys.filter { it !in own && plain(it) in beside && store.isKnown(it, before) && least(eased(before, emptyList(), listOf(it), 0f)) < held - HOLDS }
        var low = 0f
        var high = 1f
        if (muscles.isNotEmpty() || tapes.isNotEmpty()) repeat(ROUNDS) {
            val share = (low + high) / 2f
            if (least(eased(before, muscles, tapes, share)) <= cm) low = share else high = share
        }
        val after = eased(before, muscles, tapes, low)
        val reached = maxOf(cm, least(after))
        fun percent(v: Float) = "${BodyControls.percent(v)} %"
        val others = muscles.map { k ->
            val side = if (k.endsWith("_left")) "Left " else if (k.endsWith("_right")) "Right " else ""
            val name = SizeStatistics.muscle(k.removeSuffix("_left").removeSuffix("_right"))
            Concession(if (side.isEmpty()) name else side + name.lowercase(), percent(before.growth.getValue(k)), percent(after.growth.getValue(k)))
        } + tapes.map { s -> Concession(SizeStatistics.nameOf(s), "${BodyControls.tenths(store.cm(s).toFloat())} cm", "${BodyControls.tenths(store.cm(s, after).toFloat())} cm") }
        return Demand(
            "${SizeStatistics.nameOf(sites.first(), sites.size > 1)} below ${BodyControls.tenths(held)} cm", others,
            after.copy(sizes = after.sizes + own.associateWith { store.tapeOf(it, reached.toDouble(), now, after) })
        )
    }

    private fun plain(site: MeasurementSite): String = BodyShape.siteOf.getValue(site).removeSuffix("_l").removeSuffix("_r")

    private companion object {
        val PAIRS = BodyShape.siteOf.keys.filter { it.name.endsWith("_LEFT") }.map { it to MeasurementSite.valueOf(it.name.removeSuffix("LEFT") + "RIGHT") }.flatMap { (l, r) -> listOf(l to r, r to l) }.toMap()
        const val REST_MS = 120L
        const val WASTED = 0.5f
        const val GROWTH_STEP = 0.025f

        /** centimetres something has to make of a tape to count as holding it */
        const val HOLDS = 0.15f
        const val ROUNDS = 7
    }
}

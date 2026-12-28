package com.ashrdev.aznd.ui.body3d

/** One MRP1 morph: sparse deltas in metres (three floats for each entry of [vertex]), rest pose, applied before skinning. */
class BodyMorph(
    val name: String,
    val kind: Int,
    val drivers: List<String>,
    val vertex: IntArray,
    val delta: FloatArray
) {
    val count: Int get() = vertex.size

    companion object {
        const val HYPER = 0
        const val ATROPHY = 1
        const val IN_BETWEEN = 2
        const val CORRECTIVE = 3
    }
}

/**
 * All the morphs of one muscle: the full hypertrophy [hyper] (weight 1 = elite target), an optional [mid] shape that is the whole delta at weight 0.5
 * (in-between), and an optional [atrophy] shape (weight -1 = atrophy floor). [index] is the channel number in [BodyMorphSet.channels].
 */
class BodyMorphChannel(val index: Int, val name: String, val hyper: BodyMorph?, val mid: BodyMorph?, val atrophy: BodyMorph?)

/** A group corrective: its delta is applied with the weight min(drivers' hypertrophy weights, clamped to 0..1). [driverChannels] lists, per driver, the channels it names. */
class BodyCorrective(val morph: BodyMorph, val driverChannels: List<IntArray>)

/**
 * The morphs of an asset (chunk MRP1). Blending, per muscle channel with weight w:
 *  - w >= 0: piecewise linear through (0, rest), (0.5, mid) when there is an in-between, (1, hyper); beyond 1 it continues along the last segment
 *  - w < 0: -w times the atrophy shape (up to 1), or the hypertrophy shape run backwards down to the muscle's [BodyMorphLimit.floor] when there is none
 */
class BodyMorphSet(val morphs: List<BodyMorph>, val limits: Map<String, BodyMorphLimit> = emptyMap()) {
    val channels: List<BodyMorphChannel>
    val correctives: List<BodyCorrective>

    init {
        val names = LinkedHashSet<String>()
        for (m in morphs) if (m.kind != BodyMorph.CORRECTIVE) names.add(m.name)
        val list = ArrayList<BodyMorphChannel>()
        for (n in names) {
            val same = morphs.filter { it.name == n }
            list.add(BodyMorphChannel(list.size, n, same.firstOrNull { it.kind == BodyMorph.HYPER }, same.firstOrNull { it.kind == BodyMorph.IN_BETWEEN }, same.firstOrNull { it.kind == BodyMorph.ATROPHY }))
        }
        channels = list
        correctives = morphs.filter { it.kind == BodyMorph.CORRECTIVE }.map { c -> BodyCorrective(c, c.drivers.map { d -> driverChannels(c.name, d, list) }) }
    }

    /** The morph with its coefficients for channel weight [w]: fills [coef] with (hyper, mid, atrophy) factors. */
    fun coefficients(w: Float, ch: BodyMorphChannel, coef: FloatArray) {
        coef[0] = 0f; coef[1] = 0f; coef[2] = 0f
        if (w > 0f) {
            val x = minOf(w, mostOf(ch.name))
            if (ch.mid != null) {
                val t = (x - 0.5f) * 2f
                if (x <= 0.5f) coef[1] = x * 2f else { coef[1] = 1f - t; coef[0] = t }
            } else coef[0] = x
        } else if (w < 0f) {
            if (ch.atrophy != null) coef[2] = minOf(-w, limitOf(ch.name).least) else coef[0] = maxOf(w, -limitOf(ch.name).floor)
        }
    }

    fun limitOf(name: String): BodyMorphLimit = limits[name] ?: BodyMorphLimit.Default

    /** The highest weight the muscle [name] is blended to. */
    fun mostOf(name: String): Float = largest(name)

    /** the lowest weight a common site weight can usefully take */
    val minWeight: Float = -(channels.maxOfOrNull { if (it.atrophy != null) limitOf(it.name).least else limitOf(it.name).floor } ?: 1f)

    companion object {
        /** the highest weight blended: about as large as muscle gets. Anything bigger is a bigger frame, not more muscle on the same one */
        const val MAX_WEIGHT = 1.0f

        /** the trapezius lies free on the shoulders and no tape goes round it: it can rise much further than a muscle on a limb */
        private const val MAX_TRAPEZIUS = 1.7f

        /** the cap of the shoulder: about 3 cm thicker than at rest, which no one has (see [BodyDeltoid]) */
        private const val MAX_DELTOID = 1.05f

        private fun largest(name: String): Float = if (name.startsWith("trapezius")) MAX_TRAPEZIUS else if (name.startsWith("deltoid")) MAX_DELTOID else MAX_WEIGHT

        private fun sideOf(n: String) = if (n.endsWith("_left")) "_left" else if (n.endsWith("_right")) "_right" else ""

        private fun driverChannels(corrective: String, driver: String, channels: List<BodyMorphChannel>): IntArray {
            val side = sideOf(corrective)
            val dSide = sideOf(driver)
            val dBase = driver.removeSuffix(dSide)
            return channels.filter { ch ->
                val cs = sideOf(ch.name)
                val base = ch.name.removeSuffix(cs)
                val sideOk = if (dSide.isNotEmpty()) cs == dSide else side.isEmpty() || cs == side || cs.isEmpty()
                (base == dBase || base.startsWith(dBase + "_")) && sideOk
            }.map { it.index }.toIntArray()
        }

        internal fun read(r: LeReader): BodyMorphSet {
            val n = r.u16()
            val out = ArrayList<BodyMorph>(n)
            repeat(n) {
                val name = r.string(r.u8())
                val kind = r.u8()
                val dc = r.u8()
                val drivers = List(dc) { r.string(r.u8()) }
                val nnz = r.i32()
                val idx = IntArray(nnz) { r.i32() }
                val d = FloatArray(nnz * 3) { r.i16() * 0.0001f }
                out.add(BodyMorph(name, kind, drivers, idx, d))
            }
            return BodyMorphSet(out)
        }
    }
}

/** Where on a muscle's growth line two known shapes lie (chunk MPS1): [elite] is the weight of a very well trained muscle, [floor] how far below zero the starved one is, and [least] the same for one with a shape of its own for that. */
class BodyMorphLimit(val elite: Float, val floor: Float, val least: Float = 1f) {
    companion object {
        val Default = BodyMorphLimit(0.30f, 0.28f)

        internal fun read(r: LeReader, morphs: BodyMorphSet): Map<String, BodyMorphLimit> {
            val n = r.u16()
            return List(n) { BodyMorphLimit(r.f32(), r.f32()) }.zip(morphs.morphs) { l, m -> m.name to l }.toMap()
        }
    }
}

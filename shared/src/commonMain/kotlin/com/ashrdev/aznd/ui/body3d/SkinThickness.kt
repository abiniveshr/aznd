package com.ashrdev.aznd.ui.body3d

/**
 * How thick skin and fat together lie over the muscle at every [FatSite], metres. This is the t that relief is damped by, see [SeatNumbers.shows]. The fat is that of
 * [FatModel.thickness], the one source for mass, outline and relief; it is never 0, since skin alone is about [SKIN].
 */
object SkinThickness {
    const val SKIN = 0.002f

    /** Metres of skin and fat at every [FatSite], in the order of its entries; [sex] 0 a man, 1 a woman. */
    fun sites(sex: Float, fat: FatShape): FloatArray {
        val mm = FatModel.thickness(sex.coerceIn(0f, 1f), fat)
        return FloatArray(mm.size) { SKIN + mm[it] / 1000f }
    }

    /** [sites] for one point that goes by [count] places: [site] their numbers and [share] in 255, from [from] on. */
    fun point(sites: FloatArray, site: ByteArray, share: ByteArray, from: Int, count: Int = SkinAsset.PLACES): Float {
        var sum = 0f
        var all = 0f
        for (k in from until from + count) {
            val w = (share[k].toInt() and 0xFF).toFloat()
            sum += sites[site[k].toInt()] * w
            all += w
        }
        return if (all > 0f) sum / all else SKIN
    }
}

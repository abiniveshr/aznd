package com.ashrdev.aznd.ui.theme

import com.ashrdev.aznd.platform.AppFiles
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.platform.formatUs
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.uptimeNanos
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import kotlin.concurrent.Volatile

/**
 * Pattern tiles kept as files in the cache folder, so a cold start loads them instead of working them out again.
 *
 * A file is named from what the tile is (kind, tint if the kind is tinted, seed, [PatternMath.GENERATOR_VERSION]), not
 * from the theme that asked for it, so every theme, dashboard look and Flex card that uses the same tile shares one
 * file. It holds the width and height as two ints, then the ARGB pixels as ints: loading needs no decoding.
 */
object PatternBake {
    private const val DIR = "pattern_bake"
    private const val EXT = ".px"
    private const val TEMP = ".tmp"
    private const val MAX_SIDE = 4096
    private const val RECENT_MS = 14L * 24 * 60 * 60 * 1000
    private const val STALE_TEMP_MS = 10L * 60 * 1000

    /** How long after the app starts the first sweep waits, so it does not compete with the first screens. */
    const val FIRST_SWEEP_DELAY_MS = 8_000L

    @Volatile
    private var settingsFactory: SettingsFactory? = null

    @Volatile
    private var platform: BakePlatform? = null

    @Volatile
    private var dir: String? = null

    /**
     * Adds the tiles of the stores this code does not know (the Flex presets, on Android) to the collection; throws if one
     * cannot be read, so the sweep keeps what was touched lately. Set by the platform before [init].
     */
    @Volatile
    var otherTiles: ((MutableCollection<TileKey>) -> Unit)? = null

    /** One tile: [tint] is already 0 for a kind that is not tinted. */
    class TileKey(val kind: PatternKind, tint: Int, val seed: Int) {
        val tint: Int = if (kind.tinted) tint and 0xFFFFFF else 0
        val name: String get() = nameOf(kind, tint, seed)
        override fun equals(other: Any?): Boolean = other is TileKey && other.kind == kind && other.tint == tint && other.seed == seed
        override fun hashCode(): Int = (kind.ordinal * 31 + tint) * 31 + seed
    }

    fun init(files: AppFiles, settings: SettingsFactory, platform: BakePlatform) {
        settingsFactory = settings
        this.platform = platform
        dir = joinPath(files.cacheDir, DIR)
    }

    /** The file name (without extension) of a tile; also the key of the memory cache. */
    fun nameOf(kind: PatternKind, tint: Int, seed: Int): String {
        val colour = if (kind.tinted) formatUs("%06X", tint and 0xFFFFFF) else "0"
        return "${kind.name}_${colour}_${seed}_v${PatternMath.GENERATOR_VERSION}"
    }

    /** The baked pixels, or null when there is no file or it is not a whole, sane one. */
    fun load(name: String): PatternPixels? {
        val d = dir ?: return null
        val path = joinPath(d, name + EXT)
        return try {
            if (!Fs.isFile(path)) return null
            val bytes = Fs.readBytes(path) ?: return null
            val len = bytes.size.toLong()
            if (len < 8 || len > Int.MAX_VALUE) return null
            val w = readInt(bytes, 0)
            val h = readInt(bytes, 4)
            if (w <= 0 || h <= 0 || w > MAX_SIDE || h > MAX_SIDE) return null
            if (len != 8L + w.toLong() * h * 4L) return null
            val px = IntArray(w * h)
            for (i in px.indices) px[i] = readInt(bytes, 8 + i * 4)
            PatternPixels(w, h, px)
        } catch (_: Exception) {
            null
        }
    }

    private fun readInt(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)

    private fun writeInt(b: ByteArray, at: Int, v: Int) {
        b[at] = (v ushr 24).toByte()
        b[at + 1] = (v ushr 16).toByte()
        b[at + 2] = (v ushr 8).toByte()
        b[at + 3] = v.toByte()
    }

    /** Writes the tile; a failure only means it is made again next time. */
    fun save(name: String, p: PatternPixels) {
        val d = dir ?: return
        val temp = joinPath(d, "$name.${uptimeNanos()}$TEMP")
        try {
            Fs.mkdirs(d)
            val buf = ByteArray(8 + p.px.size * 4)
            writeInt(buf, 0, p.w)
            writeInt(buf, 4, p.h)
            for (i in p.px.indices) writeInt(buf, 8 + i * 4, p.px[i])
            if (!Fs.writeBytes(temp, buf)) {
                Fs.delete(temp)
                return
            }
            if (!Fs.rename(temp, joinPath(d, name + EXT))) Fs.delete(temp)
        } catch (_: Exception) {
            Fs.delete(temp)
        }
    }

    // ------------------------------------------------------------------------------------------
    // Which tiles a look needs
    // ------------------------------------------------------------------------------------------

    internal fun addTiles(out: MutableCollection<TileKey>, patterns: List<PatternSpec>, activeOnly: Boolean) {
        for (p in patterns) {
            if (p.kind == PatternKind.NONE || (activeOnly && !p.isActive)) continue
            for (l in PatternMath.layers(p.kind)) out += TileKey(p.kind, p.tint, p.seed + l.seedShift)
        }
    }

    private fun addTiles(out: MutableCollection<TileKey>, palette: Palette, activeOnly: Boolean) {
        for (fill in palette.fills.values) addTiles(out, fill.patterns, activeOnly)
    }

    /** The tiles [settings] draws with: the palette that is showing now first, then the other. */
    fun themeTiles(settings: ThemeSettings, activeOnly: Boolean = true): Set<TileKey> {
        val out = LinkedHashSet<TileKey>()
        val dark = when (settings.mode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> platform?.systemDark() ?: false
        }
        val first = if (dark) settings.dark else settings.light
        val second = if (dark) settings.light else settings.dark
        addTiles(out, first, activeOnly)
        addTiles(out, second, activeOnly)
        return out
    }

    /** Adds what the dashboard look and the other stores use; false if one of them could not be read. */
    private fun addOtherTiles(out: MutableCollection<TileKey>, settings: SettingsFactory): Boolean {
        var complete = true
        // Reading only: the constructors and getters below do not write or touch the UI.
        runCatching {
            val look = DashboardStore(settings).look
            addTiles(out, look.bgPatterns, false)
            addTiles(out, look.tileFill.patterns, false)
        }.onFailure { complete = false }
        val more = otherTiles
        if (more != null) runCatching { more(out) }.onFailure { complete = false }
        return complete
    }

    /**
     * Deletes the baked files nothing uses any more: not the committed theme's (light and dark), the dashboard look's
     * or the Flex cards', and not one that is being loaded or made right now. If one of the stores cannot be read, a
     * file touched in the last 14 days stays. Runs on a background thread.
     */
    fun sweep(settings: ThemeSettings) {
        val settingsFactory = settingsFactory ?: return
        val d = dir ?: return
        val files = Fs.list(d) ?: return
        val keep = HashSet<String>()
        for (t in themeTiles(settings, activeOnly = false)) keep += t.name
        val others = LinkedHashSet<TileKey>()
        val complete = addOtherTiles(others, settingsFactory)
        for (t in others) keep += t.name
        val now = nowMillis()
        for (n in files) {
            val f = joinPath(d, n)
            if (n.endsWith(TEMP)) {
                if (now - Fs.lastModified(f) > STALE_TEMP_MS) Fs.delete(f)
                continue
            }
            if (!n.endsWith(EXT)) continue
            val base = n.removeSuffix(EXT)
            if (base in keep || PatternTiles.isBusy(base)) continue
            if (!complete && now - Fs.lastModified(f) < RECENT_MS) continue
            Fs.delete(f)
        }
    }

    /** Brings the committed theme's tiles into memory (baking the new ones), then sweeps once they are done. */
    fun afterCommit(settings: ThemeSettings) {
        PatternTiles.prefetch(themeTiles(settings))
        PatternTiles.background(0L) { sweep(ThemeStore.settings.value) }
    }

    /** At start: loads (or bakes) the tiles of the saved theme, and sweeps a little later. */
    fun prewarm(settings: ThemeSettings) {
        PatternTiles.prefetch(themeTiles(settings))
        PatternTiles.background(FIRST_SWEEP_DELAY_MS) { sweep(ThemeStore.settings.value) }
    }
}

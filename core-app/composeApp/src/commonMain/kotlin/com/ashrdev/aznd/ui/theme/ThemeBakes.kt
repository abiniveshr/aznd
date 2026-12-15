package com.ashrdev.aznd.ui.theme

import com.ashrdev.aznd.platform.AppFiles
import com.ashrdev.aznd.platform.SettingsFactory

/**
 * What the theme code needs from the pattern / screen bakes. [AppThemeBakes] is the one implementation, on every platform:
 * it delegates to PatternBake and ScreenBakes.
 */
interface ThemeBakes {
    /** Gives the bakes their storage; called once, before the saved theme is read. */
    fun init()

    var size: BakeSize?
    val required: Set<BakeId>

    fun readyFor(settings: ThemeSettings): Boolean
    fun systemDark(): Boolean
    fun themeSets(settings: ThemeSettings, dark: Boolean): Set<BakeId>
    fun setThemeRequired(sets: Set<BakeId>)
    fun missing(sets: Set<BakeId>, size: BakeSize): Set<BakeId>
    suspend fun ensure(sets: Set<BakeId>, size: BakeSize, onProgress: (done: Int, total: Int) -> Unit)
    fun prebake(sets: Set<BakeId>, size: BakeSize)
    fun retainOnly(sets: Set<BakeId>, size: BakeSize)
    fun clearAll()

    /** Bytes the baked screens take on disk now. */
    fun storedBytes(): Long
    fun sweepAsync(settings: ThemeSettings)

    /** After a theme is committed (runs on the saver thread). */
    fun afterCommit(settings: ThemeSettings)

    /** At start: loads the saved theme's pattern tiles. */
    fun prewarm(settings: ThemeSettings)
}

/** What the bakes ask the system. */
interface BakePlatform {
    /** True when the system is in its dark mode (for a theme that follows the system). */
    fun systemDark(): Boolean

    /** The card colour of the system's dynamic ("Material You") scheme for [dark], or null where there is none. */
    fun dynamicCardArgb(dark: Boolean): Int?
}

/** The bakes of every platform: the pattern tiles ([PatternBake], in the cache folder) and the screens ([ScreenBakes], in the data folder). */
class AppThemeBakes(
    private val files: AppFiles,
    private val settings: SettingsFactory,
    private val platform: BakePlatform
) : ThemeBakes {
    override fun init() {
        PatternBake.init(files, settings, platform)
        ScreenBakes.init(files, settings, platform)
    }

    override var size: BakeSize?
        get() = ScreenBakes.size
        set(value) { ScreenBakes.size = value }
    override val required: Set<BakeId> get() = ScreenBakes.required
    override fun storedBytes(): Long = ScreenBakes.storedBytes()

    override fun readyFor(settings: ThemeSettings) = ScreenBakes.readyFor(settings)
    override fun systemDark() = ScreenBakes.systemDark()
    override fun themeSets(settings: ThemeSettings, dark: Boolean) = ScreenBakes.themeSets(settings, dark)
    override fun setThemeRequired(sets: Set<BakeId>) = ScreenBakes.setThemeRequired(sets)
    override fun missing(sets: Set<BakeId>, size: BakeSize) = ScreenBakes.missing(sets, size)
    override suspend fun ensure(sets: Set<BakeId>, size: BakeSize, onProgress: (done: Int, total: Int) -> Unit) =
        ScreenBakes.ensure(sets, size, onProgress)
    override fun prebake(sets: Set<BakeId>, size: BakeSize) = ScreenBakes.prebake(sets, size)
    override fun retainOnly(sets: Set<BakeId>, size: BakeSize) = ScreenBakes.retainOnly(sets, size)
    override fun clearAll() = ScreenBakes.clearAll()
    override fun sweepAsync(settings: ThemeSettings) = ScreenBakes.sweepAsync(settings)
    override fun afterCommit(settings: ThemeSettings) = PatternBake.afterCommit(settings)
    override fun prewarm(settings: ThemeSettings) = PatternBake.prewarm(settings)
}

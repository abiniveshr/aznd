package com.ashrdev.aznd.ui.decor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.platform.getStringSet
import com.ashrdev.aznd.platform.putStringSet
import com.ashrdev.aznd.ui.common.share.FlexBlockType
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One kind of element a decoration can be attached to. */
class DecorType(val key: String, val label: String, val group: String, val aspect: Float)

/** The element types. App ones are drawn by shared components ([decorated]); "flex.*" ones by the Flex painter. */
object DecorTypes {
    const val CARD = "card"
    const val HIGHLIGHT = "highlight"
    const val INNER = "inner_card"
    const val BUTTON = "button"
    const val TOP_BAR = "top_bar"
    const val BOTTOM_BAR = "bottom_bar"
    const val CALENDAR = "calendar"
    const val GRAPH = "graph"
    const val STAT_TILE = "stat_tile"
    const val SCREEN = "screen"
    const val POSTER = "flex.poster"

    fun flexKey(t: FlexBlockType) = "flex.${t.name}"

    val app: List<DecorType> = listOf(
        DecorType(CARD, "Card", "App", 2.4f), DecorType(HIGHLIGHT, "Highlight card", "App", 2.4f),
        DecorType(INNER, "Inner card", "App", 3.2f), DecorType(BUTTON, "Button", "App", 3.4f),
        DecorType(TOP_BAR, "Top bar", "App", 6f), DecorType(BOTTOM_BAR, "Bottom bar", "App", 6f),
        DecorType(CALENDAR, "Calendar", "App", 1.3f), DecorType(GRAPH, "Graph", "App", 1.9f),
        DecorType(STAT_TILE, "Stat tile", "App", 1.9f), DecorType(SCREEN, "Whole screen", "App", 0.55f)
    )
    val flex: List<DecorType> by lazy {
        listOf(DecorType(POSTER, "Poster", "Flex", 0.8f)) + FlexBlockType.entries.map { DecorType(flexKey(it), it.label, "Flex", 2.2f) }
    }
    val all: List<DecorType> by lazy { app + flex }
    fun byKey(key: String): DecorType = all.firstOrNull { it.key == key } ?: DecorType(key, key.substringAfterLast('.').replace('_', ' ').replaceFirstChar { it.uppercase() }, "Other", 2f)
}

/** The screen a decorated element is on. Scaffolds and routes provide it; a screen with none falls back to its navigation route. */
val LocalScreenId = compositionLocalOf<String?> { null }

/** Pins [id] as the screen for [content] (harness, previews, a screen outside navigation). */
@Composable
fun ProvideScreenId(id: String, content: @Composable () -> Unit) = CompositionLocalProvider(LocalScreenId provides id, content = content)

/** The screen of the calling composable: the provided id, else the navigation route's name ("workout_detail/{id}" is "workout_detail"). */
@Composable
fun currentScreenId(): String {
    LocalScreenId.current?.let { return it }
    val route = (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.destination?.route
    return route?.let { r -> r.takeWhile { it != '/' && it != '?' && it != '{' } }?.ifBlank { null } ?: "app"
}

object DecorScreens {
    const val FLEX_POSTER = "flex_poster"

    private val appTypes = listOf(DecorTypes.CARD, DecorTypes.TOP_BAR, DecorTypes.BOTTOM_BAR, DecorTypes.BUTTON, DecorTypes.SCREEN)

    /** Screens known up front (id to label) and the element types each has. Screens the app reaches later are added by the runtime registry. */
    val catalog: Map<String, Pair<String, Set<String>>> by lazy {
        fun s(label: String, vararg extra: String) = label to (appTypes + extra).toSet()
        linkedMapOf(
            "home" to s("Home", DecorTypes.HIGHLIGHT, DecorTypes.STAT_TILE, DecorTypes.GRAPH, DecorTypes.CALENDAR),
            "workouts" to s("Workouts", DecorTypes.INNER),
            "workout_session" to s("Workout session", DecorTypes.INNER, DecorTypes.HIGHLIGHT),
            "workout_summary" to s("Workout summary", DecorTypes.STAT_TILE, DecorTypes.HIGHLIGHT),
            "workout_detail" to s("Workout detail", DecorTypes.GRAPH, DecorTypes.STAT_TILE),
            "workout_history" to s("Workout history", DecorTypes.CALENDAR),
            "session_detail" to s("Session detail", DecorTypes.STAT_TILE, DecorTypes.INNER),
            "nutrition" to s("Nutrition", DecorTypes.GRAPH, DecorTypes.STAT_TILE),
            "body" to s("Body", DecorTypes.GRAPH, DecorTypes.STAT_TILE),
            "routines" to s("Routines", DecorTypes.CALENDAR, DecorTypes.STAT_TILE),
            "streak_detail" to s("Streak", DecorTypes.CALENDAR, DecorTypes.STAT_TILE),
            "settings" to s("Settings"),
            "appearance" to s("Appearance", DecorTypes.HIGHLIGHT, DecorTypes.INNER, DecorTypes.CALENDAR, DecorTypes.GRAPH, DecorTypes.STAT_TILE),
            "flex" to s("Flex"),
            FLEX_POSTER to ("Flex poster" to (listOf(DecorTypes.POSTER) + FlexBlockType.entries.map { DecorTypes.flexKey(it) }).toSet())
        )
    }

    fun label(id: String): String = catalog[id]?.first ?: id.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/**
 * Which (screen, element type) pairs exist. The static catalog is the start; every [decorated] element that composes
 * records its pair, and the pairs are kept on disk, so a module later placed on another screen makes that screen appear
 * in the decor editor's scope list with no per-screen work.
 */
object DecorRegistry {
    private const val PREFS = "aznd_decor"
    private const val KEY = "seen"
    private var prefs: Settings? = null
    private val _seen = MutableStateFlow<Set<String>>(emptySet())
    val seen: StateFlow<Set<String>> = _seen.asStateFlow()

    fun init(settings: SettingsFactory) {
        if (prefs != null) return
        val p = settings.open(PREFS)
        prefs = p
        _seen.value = p.getStringSet(KEY, emptySet()).toSet()
    }

    /** Notes that [type] composed on [screen]; a no-op once known. */
    fun record(screen: String, type: String) {
        val k = "$screen|$type"
        if (k in _seen.value) return
        _seen.value = _seen.value + k
        prefs?.putStringSet(KEY, _seen.value)
    }

    /** Every screen id with at least one element type: the catalog's plus the recorded ones, in catalog order then alphabetical. */
    fun screens(): List<String> {
        val extra = _seen.value.map { it.substringBefore('|') }.filter { it !in DecorScreens.catalog }.distinct().sorted()
        return DecorScreens.catalog.keys.toList() + extra
    }

    fun typesOf(screen: String): Set<String> =
        (DecorScreens.catalog[screen]?.second ?: emptySet()) + _seen.value.filter { it.startsWith("$screen|") }.map { it.substringAfter('|') }

    /** The screens [type] is known on. */
    fun screensWith(type: String): List<String> = screens().filter { type in typesOf(it) }
}

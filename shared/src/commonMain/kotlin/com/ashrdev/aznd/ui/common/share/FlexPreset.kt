package com.ashrdev.aznd.ui.common.share

/**
 * One preset per place a card can be shared from. A preset decides which blocks a card starts with and
 * how it looks; the person's edits are remembered per preset (see [FlexPresetStore]). The arguments a
 * preset needs travel in the route: [a] / [b] are ids, [s] is a text key.
 *
 *  HOME        none                         the general "flex" card: streaks, top lifts
 *  SESSION     a = session id               one finished session
 *  WORKOUT     a = workout id               a saved workout (template)
 *  EXERCISE    a = workout id, b = exercise id   one exercise's 1RM progress
 *  STREAK_DAY  a = streak id, s = date      one saved streak day
 */
enum class FlexPreset(val id: String, val label: String) {
    HOME("home", "Flex"),
    SESSION("session", "Workout session"),
    WORKOUT("workout", "Workout"),
    EXERCISE("exercise", "Exercise"),
    STREAK_DAY("streak_day", "Streak day");

    companion object {
        fun fromId(id: String?): FlexPreset = entries.firstOrNull { it.id == id } ?: HOME
    }
}

/** The navigation route that opens Flex on this preset. */
fun FlexPreset.route(
    a: Long = -1L,
    b: Long = -1L,
    s: String = "",
    aspect: FlexAspect? = null,
    card: String = "",
    then: Long = -1L
): String =
    flexRoutePath(id, a, b, encodeUriComponent(s), aspect?.name.orEmpty(), encodeUriComponent(card), then)

/**
 * The Flex route's path for already-encoded arguments; the one place its shape is written (the `Destination.Flex` pattern
 * `flex/{preset}?a={a}&b={b}&s={s}&aspect={aspect}&card={card}&then={then}` and its createRoute follow it).
 */
fun flexRoutePath(preset: String, a: Long, b: Long, s: String, aspect: String, card: String, then: Long): String =
    "flex/$preset?a=$a&b=$b&s=$s&aspect=$aspect&card=$card&then=$then"

/** [s] escaped for use inside a navigation route (Android: Uri.encode). */
expect fun encodeUriComponent(s: String): String

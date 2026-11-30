package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.domain.streaks.epochDayOfMillis

// ---------------------------------------------------------------------------------------------
// "Then vs now" for sessions: the Then cards ([FlexBlock.then]) show the session of the SAME workout nearest to
// (the Now session's date minus a gap). Plain Kotlin (no Android), tested on the JVM.
// ---------------------------------------------------------------------------------------------

data class FlexSessionInfo(
    val id: Long, val name: String, val startedAt: Long, val volumeKg: Double,
    val exerciseNames: List<String>, val workoutId: Long?
)

/**
 * The session [then] looks for, seen from [now]: of the other sessions of the same workout that are before [now] (a freestyle session,
 * one without a workout, matches by name), the one whose day is nearest to [now]'s day moved back by the gap (and by [FlexCompare.back] more gaps).
 * Two equally near: the older one. Null when there is none: the card is then an empty slot the person fills.
 */
fun thenSession(sessions: List<FlexSessionInfo>, now: FlexSessionInfo, then: FlexCompare): FlexSessionInfo? {
    val nowDay = epochDayOfMillis(now.startedAt)
    val target = flexShift(nowDay, then.gap.length * (1 + then.back.coerceAtLeast(0)), then.gap.unit)
    fun sameWorkout(s: FlexSessionInfo) = if (now.workoutId != null) s.workoutId == now.workoutId else s.workoutId == null && s.name == now.name
    return sessions
        .filter { it.id != now.id && sameWorkout(it) && epochDayOfMillis(it.startedAt) < nowDay }
        .minWithOrNull(compareBy<FlexSessionInfo> { Math.abs(epochDayOfMillis(it.startedAt) - target) }.thenBy { it.startedAt })
}

/** The cards that show the later session of a pair: in a group, with no [FlexBlock.then] of their own. */
private fun FlexSpec.nowCards(): List<FlexBlock> = blocks.filter { it.group != 0 && it.then == null && it.showsSession }

/** The cards that show the earlier session of a pair ([FlexBlock.then] is set). */
private fun FlexSpec.thenCards(): List<FlexBlock> = blocks.filter { it.then != null && it.showsSession }

/**
 * The word over the stats of a card of a Then vs now pair: "THEN" on the earlier session's cards, "NOW" on the later one's (a card in a group with
 * a Then card); blank for any other card.
 */
fun FlexSpec.pairKicker(b: FlexBlock): String = when {
    b.then != null && b.showsSession -> "THEN"
    b.group != 0 && b.showsSession && blocks.any { it.group == b.group && it.then != null } -> "NOW"
    else -> ""
}

/** The compare a Then card follows: the person's own change (its binding), else the preset's. */
fun FlexBlock.thenOf(binding: FlexBinding?): FlexCompare? = binding?.then ?: then

/** The Now session of [spec] under these choices: the first Now card that has one. */
private fun FlexBindings.nowSession(spec: FlexSpec, sessions: List<FlexSessionInfo>): FlexSessionInfo? {
    val id = spec.nowCards().firstNotNullOfOrNull { this[it.id]?.sessionId } ?: return null
    return sessions.firstOrNull { it.id == id }
}

/**
 * These choices with the Then cards of [spec] that are linked following the Now session: each shows the session [thenSession] finds,
 * or none (an empty slot) when there is none. Nothing changes while no Now card has a session, and a Then card that is not linked stays as it is.
 */
fun FlexBindings.followingNow(spec: FlexSpec, sessions: List<FlexSessionInfo>): FlexBindings {
    val now = nowSession(spec, sessions) ?: return this
    var out = this
    for (card in spec.thenCards()) {
        val compare = card.thenOf(this[card.id]) ?: continue
        if (!compare.linked) continue
        val found = thenSession(sessions, now, compare)
        out = out + (card.id to (out[card.id] ?: FlexBinding()).copy(sessionId = found?.id, exerciseNames = null, then = compare))
    }
    return out
}

/**
 * These choices with the Then pair of the card [id] set to [compare] (more or fewer gaps back, linked or not): every card of its group takes
 * it and shows the session looked up again from the Now session. Linking again starts from one gap back. While unlinked, a later change of the
 * Now session leaves the Then session alone ([followingNow]).
 */
fun FlexBindings.withThen(spec: FlexSpec, sessions: List<FlexSessionInfo>, id: Int, compare: FlexCompare): FlexBindings {
    val card = spec.blocks.firstOrNull { it.id == id && it.then != null } ?: return this
    val relinked = compare.linked && card.thenOf(this[id])?.linked == false
    val next = if (relinked) compare.copy(back = 0) else compare
    val now = nowSession(spec, sessions)
    val found = if (now == null) null else thenSession(sessions, now, next)
    var out = this
    for (c in spec.thenCards().filter { it.id == id || (card.group != 0 && it.group == card.group) }) {
        out = out + (c.id to (out[c.id] ?: FlexBinding()).copy(then = next, sessionId = found?.id, exerciseNames = null))
    }
    return out
}

/**
 * These choices with [chosen] for the card [id] ([choosing]) and the Then cards following. Picking the Now session picks the Then one again
 * (the linked Then cards); picking a Then session by hand sets it and unlinks that pair, so it stays when Now changes.
 */
fun FlexBindings.choosingThen(spec: FlexSpec, sessions: List<FlexSessionInfo>, id: Int, chosen: FlexBinding): FlexBindings {
    val out = choosing(spec, id, chosen)
    val card = spec.blocks.firstOrNull { it.id == id } ?: return out
    if (!card.showsSession || chosen.sessionId == this[id]?.sessionId) return out
    if (card.then == null) return out.followingNow(spec, sessions)
    val unlinked = card.thenOf(this[id])?.copy(linked = false) ?: return out
    var next = out
    for (c in spec.thenCards().filter { it.id == id || (card.group != 0 && it.group == card.group) }) {
        next = next + (c.id to (next[c.id] ?: FlexBinding()).copy(then = unlinked))
    }
    return next
}

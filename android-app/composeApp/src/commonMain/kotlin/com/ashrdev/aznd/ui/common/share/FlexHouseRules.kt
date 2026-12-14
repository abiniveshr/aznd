package com.ashrdev.aznd.ui.common.share

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/*
 * The house rules: the conventions the shipped presets follow, as one table, so a card added to a poster looks like the cards of the
 * presets (and a change to the presets is a change to the rules, with nothing to keep in step). Per kind of card (and, for workout
 * statistics, per what they show) it holds the look a new card starts with: its variant, how its content sits in its tile, how its
 * entries are spaced, how many entries it lists and its detail switch.
 *
 * The table is read from the shipped presets ([flexShippedPresets]): for a kind, the variant most of its cards use, and among the cards
 * of that variant the most common setting of each of the others. Where no preset has a card of the kind, the explicit fallbacks below
 * stand in. Pure data (no Android): the JVM harness compiles this file.
 */
object FlexHouseRules {
    /** What a new card of a kind starts with. */
    data class Convention(
        val variant: Int,
        val hAlign: FlexAlign,
        val vAlign: FlexVAlign,
        val spacing: FlexSpacing,
        /** Always [FlexPin.AUTO]: the engine no longer pins cards (the field stays for stored cards). */
        val pin: FlexPin,
        val limit: Int,
        val flag: Boolean
    )

    /** A kind of card in the table: its type and, for workout statistics, what they show. */
    private data class Kind(val type: FlexBlockType, val stat: FlexWorkoutStat?)

    private fun kindOf(b: FlexBlock) = Kind(b.type, b.stat.takeIf { b.type == FlexBlockType.WORKOUT_STATS })

    /** The settings when no shipped preset has a card of the kind: content at the start and top, packed, three entries. */
    private fun fallback(type: FlexBlockType, stat: FlexWorkoutStat?): Convention = Convention(
        variant = 0, hAlign = FlexAlign.START, vAlign = FlexVAlign.TOP, spacing = FlexSpacing.PACKED, pin = FlexPin.AUTO,
        limit = if (type == FlexBlockType.WORKOUT_PLAN) 8 else 3,
        // The session statistics start without their "workout and date" line (the title says it).
        flag = !(type == FlexBlockType.WORKOUT_STATS && stat == FlexWorkoutStat.SESSION)
    )

    /** The cards of the shipped presets that are on, by kind. A photo that is the backdrop and a card laid on a photo are placements, not looks: they are left out. */
    private val shipped: Map<Kind, List<FlexBlock>> by lazy {
        runCatching {
            flexShippedPresets().flatMap { it.spec.blocks }
                .filter { it.enabled && !it.overlay && !(it.type == FlexBlockType.PHOTO && it.variant == FLEX_PHOTO_BACKGROUND_VARIANT) }
                .groupBy { kindOf(it) }
        }.getOrDefault(emptyMap())
    }

    private fun <T> modal(items: List<T>): T? = items.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private val table = HashMap<Kind, Convention>()
    private val tableLock = SynchronizedObject()

    /** The convention of a kind of card: what the shipped presets do, else the fallbacks. */
    fun of(type: FlexBlockType, stat: FlexWorkoutStat? = null): Convention = synchronized(tableLock) {
        val kind = Kind(type, stat.takeIf { type == FlexBlockType.WORKOUT_STATS })
        table.getOrPut(kind) { read(kind) }
    }

    private fun read(kind: Kind): Convention {
        val base = fallback(kind.type, kind.stat)
        val cards = shipped[kind].orEmpty()
        val variant = modal(cards.map { it.variant }) ?: return base
        val same = cards.filter { it.variant == variant }
        return Convention(
            variant = variant,
            hAlign = modal(same.map { it.hAlign }) ?: base.hAlign,
            vAlign = modal(same.map { it.vAlign }) ?: base.vAlign,
            // One card is no convention for how entries are spaced.
            spacing = if (same.size > 1) modal(same.map { it.spacing }) ?: base.spacing else base.spacing,
            pin = FlexPin.AUTO,
            limit = if (kind.type.listy) modal(same.map { it.limit }) ?: base.limit else base.limit,
            flag = modal(same.map { it.flag }) ?: base.flag
        )
    }

    /** [card], a card just made, with the house look of its kind: used where a card is added so it looks like the cards of the presets. */
    fun styled(card: FlexBlock): FlexBlock {
        val k = of(card.type, card.stat)
        val variants = if (card.type == FlexBlockType.WORKOUT_STATS) card.stat.variants.size else card.type.variants.size
        return card.copy(
            variant = k.variant.coerceIn(0, (variants - 1).coerceAtLeast(0)),
            hAlign = k.hAlign, vAlign = k.vAlign, spacing = k.spacing, pin = k.pin, limit = k.limit, flag = k.flag
        )
    }
}

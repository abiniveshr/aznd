package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.common.tiling.TileTree

/*
 * Cards on a photo, as the person's choice. How it works: a card with [FlexBlock.overlay] on is laid on the nearest photo card before it in
 * the card order (the photo's "host"), inside that photo's tile, with a scrim behind it; the cards on one photo are the ones with the
 * switch on that follow it until the next photo. So "put this card on that photo" is only a move in the card order plus the switch, and
 * "take it off" is the switch off and a move to just after the photo's group. The helpers here make those moves; the editor budget-checks
 * and records them like any other change. The person does not flip the switch: a card dragged onto a photo goes on it, and is taken off by
 * dragging it out (see FlexViewPage). Where it sits on the photo is the card's pin (top, middle, bottom) and content alignment.
 */

/** True for a card that can be laid on a photo: a card of the poster that is not itself drawn as a picture (photo, chart, calendar). */
internal fun FlexBlock.canLieOnPhoto(): Boolean = parent == 0 && type.blockClass != FlexBlockClass.DRAWABLE

/** True for a photo card that cards can be laid on: on the poster, shown, and not the backdrop (every card is on that one anyway). */
internal fun FlexBlock.canHoldCards(): Boolean =
    type == FlexBlockType.PHOTO && parent == 0 && enabled && variant != FLEX_PHOTO_BACKGROUND_VARIANT && !floats

/**
 * The name of a card as the person sees it: its type, with a number from the second of a kind on the poster ("Photo", "Photo 2").
 * Cards inside a Before / after container are not counted.
 */
internal fun FlexSpec.cardName(block: FlexBlock): String {
    val same = blocks.filter { it.parent == 0 && it.type == block.type }
    val n = same.indexOfFirst { it.id == block.id }
    return if (same.size > 1 && n >= 0) "${block.type.label} ${n + 1}" else block.type.label
}

/**
 * The photo card that [cardId] is (or would be) laid on when its switch is on: the photo it chose ([FlexBlock.hostId]) while that is
 * still a photo that can hold cards, else the nearest shown photo before it; null when there is none.
 */
internal fun FlexSpec.photoBefore(cardId: Int): FlexBlock? {
    blocks.firstOrNull { it.id == cardId }?.takeIf { it.overlay && it.hostId != 0 }?.let { c ->
        blocks.firstOrNull { it.id == c.hostId && it.canHoldCards() }?.let { return it }
    }
    var host: FlexBlock? = null
    for (b in blocks) {
        if (b.id == cardId) return host
        if (b.canHoldCards()) host = b
    }
    return null
}

/** The cards laid on the photo [photoId], in card order (hidden ones too: they come back when turned on). */
internal fun FlexSpec.cardsOnPhoto(photoId: Int): List<FlexBlock> {
    val out = ArrayList<FlexBlock>()
    var host: FlexBlock? = null
    for (b in blocks) {
        if (b.canHoldCards()) host = b
        else if (b.overlay && b.canLieOnPhoto() && (if (b.hostId != 0 && blocks.any { it.id == b.hostId && it.canHoldCards() }) b.hostId else host?.id) == photoId) out += b
    }
    return out
}

/**
 * The poster with [cardId] (and the cards inside it, for a container) laid on the photo [photoId] (card order: after that photo's other
 * cards; switch on), or, for a null [photoId], taken off its photo (switch off; it stays right after that photo's cards). The poster is
 * given back as it is when the card cannot be laid there.
 */
internal fun FlexSpec.withCardOnPhoto(cardId: Int, photoId: Int?): FlexSpec {
    val card = blocks.firstOrNull { it.id == cardId } ?: return this
    if (!card.canLieOnPhoto() || (photoId == null && !card.overlay)) return this
    val host = if (photoId != null) blocks.firstOrNull { it.id == photoId && it.canHoldCards() } ?: return this else photoBefore(cardId)
    if (host == null) return copy(blocks = blocks.map { if (it.id == cardId) it.copy(overlay = false, hostId = 0) else it })
    val unit = blocks.filter { it.id == cardId || it.parent == cardId }
    val rest = blocks.filter { it.id != cardId && it.parent != cardId }
    val into = rest.toMutableList()
    into.addAll(afterPhotoCards(rest, host.id), unit.map { if (it.id == cardId) it.copy(overlay = photoId != null, hostId = photoId ?: 0, placement = FlexPlacement.RULED) else it })
    return withOrder(into)
}

/**
 * The poster with [cardId] laid on the photo [photoId] the way a drop on the photo puts it: its content aligned [hAlign] (the horizontal
 * third of the photo it was dropped in), pinned [pin] (the vertical third), and in card order after [slot] of the photo's other cards (those
 * that sit above the drop point). Given back as it is when the card cannot be laid there.
 */
internal fun FlexSpec.withCardPlacedOnPhoto(cardId: Int, photoId: Int, hAlign: FlexAlign, pin: FlexPin, slot: Int): FlexSpec {
    val laid = withCardOnPhoto(cardId, photoId)
    if (laid.blocks.firstOrNull { it.id == cardId }?.overlay != true) return this
    val styled = laid.copy(blocks = laid.blocks.map { if (it.id == cardId) it.copy(hAlign = hAlign, pin = pin) else it })
    val others = styled.cardsOnPhoto(photoId).filter { it.id != cardId }
    if (slot >= others.size) return styled
    val before = others[slot.coerceAtLeast(0)]
    val unit = styled.blocks.filter { it.id == cardId || it.parent == cardId }
    val rest = styled.blocks.filter { it.id != cardId && it.parent != cardId }
    val into = rest.toMutableList()
    into.addAll(into.indexOfFirst { it.id == before.id }, unit)
    return styled.withOrder(into)
}

/** The poster with the new card [card] laid on the photo [photoId], after that photo's other cards; unchanged when it cannot be. */
internal fun FlexSpec.withNewCardOnPhoto(photoId: Int, card: FlexBlock): FlexSpec {
    val host = blocks.firstOrNull { it.id == photoId && it.canHoldCards() } ?: return this
    if (!card.canLieOnPhoto() || blocks.any { it.id == card.id }) return this
    val list = blocks.toMutableList()
    list.add(afterPhotoCards(blocks, host.id), card.copy(overlay = true, hostId = host.id, placement = FlexPlacement.RULED))
    return withOrder(list)
}

/**
 * Where in [list] a card goes to be the last of the cards on the photo [photoId]: right after the photo and the cards laid on it
 * (the cards inside a container come with the container).
 */
private fun afterPhotoCards(list: List<FlexBlock>, photoId: Int): Int {
    var at = list.indexOfFirst { it.id == photoId } + 1
    while (at < list.size) {
        val b = list[at]
        if (b.parent != 0 || (b.overlay && b.canLieOnPhoto())) at++ else break
    }
    return at
}

/** [this] with the cards in [order] (the tiling follows the list order, as when a card is moved in Cards). */
private fun FlexSpec.withOrder(order: List<FlexBlock>): FlexSpec =
    copy(blocks = order, layout = layout?.let { TileTree.relabel(it, order.filter { b -> b.parent == 0 }.map { b -> b.id }) })

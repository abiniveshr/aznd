package com.ashrdev.aznd.ui.common.share

/*
 * Floating cards, as the person's choice (see [FlexBlock.placement]): in Tiles / Flow a card can be set free of the tiling, to be moved anywhere
 * on the poster, snapping to the poster's lines and the other cards' edges, while the other cards are tiled in the room it leaves
 * ([FlexPainter.plan]). The helpers here make the change; the editor budget-checks and records it like any other.
 */

/**
 * The poster with card [cardId] floating (at [box], where it is drawn now: it does not move) or back in the layout. A floating card is no
 * longer laid on a photo, and a photo that floats has no cards laid on it. Given back as it is when the card cannot float.
 */
internal fun FlexSpec.withFloating(cardId: Int, floating: Boolean, box: FlexBlockBox?): FlexSpec {
    val card = blocks.firstOrNull { it.id == cardId } ?: return this
    if (floating && !card.canFloat()) return this
    val wasOn = if (floating && card.type == FlexBlockType.PHOTO) cardsOnPhoto(cardId).map { it.id }.toSet() else emptySet()
    return copy(blocks = blocks.map { b ->
        when {
            b.id == cardId && floating -> b.copy(
                placement = FlexPlacement.FREE_FLOAT, overlay = false, hostId = 0,
                freeX = box?.cellLeft ?: b.freeX, freeY = box?.cellTop ?: b.freeY, freeW = box?.cellWidth ?: b.freeW, freeH = box?.cellHeight ?: b.freeH
            )
            b.id == cardId -> b.copy(placement = FlexPlacement.RULED)
            b.id in wasOn -> b.copy(overlay = false, hostId = 0)
            else -> b
        }
    })
}

/** The poster with the floating card [cardId] in the box ([x], [y], [w], [h]), card pixels. */
internal fun FlexSpec.withFloatBox(cardId: Int, x: Float, y: Float, w: Float, h: Float): FlexSpec =
    copy(blocks = blocks.map { if (it.id == cardId) it.copy(freeX = x, freeY = y, freeW = w, freeH = h) else it })

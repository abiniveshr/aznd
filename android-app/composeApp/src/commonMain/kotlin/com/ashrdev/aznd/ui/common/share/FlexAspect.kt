package com.ashrdev.aznd.ui.common.share

/**
 * Every card is laid out (in card pixels) and exported with its shorter side this long: 1080 wide for the upright
 * and square sizes, 1080 tall for 16:9 (so 1920 × 1080). A Free size card is 1080 wide; one that comes out shorter
 * than that is exported scaled up so its height is 1080.
 */
const val FLEX_CARD_SHORT = 1080

/**
 * Card sizes, in card pixels. How much a size holds is its content budget (see [FlexPainter.load]): every module
 * costs the room it needs at its least, and a module that would take the card past its budget is not added (the
 * editor says the card cannot fit any more content). [FREE] has no fixed height: the card grows or shrinks to fit
 * whatever is on it, up to a tallest card (its [height] is 0, the real height comes from the layout plan).
 */
enum class FlexAspect(val label: String, val width: Int, val height: Int) {
    SQUARE("Square 1:1", FLEX_CARD_SHORT, 1080),
    PORTRAIT("Post 4:5", FLEX_CARD_SHORT, 1350),
    STORY("Story 9:16", FLEX_CARD_SHORT, 1920),
    WIDE("Wide 16:9", 1920, FLEX_CARD_SHORT),
    FREE("Free size (fits content)", FLEX_CARD_SHORT, 0)
}

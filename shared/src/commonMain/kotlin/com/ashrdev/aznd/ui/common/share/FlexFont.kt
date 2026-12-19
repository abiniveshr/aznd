package com.ashrdev.aznd.ui.common.share

/**
 * Text styles. The first six use the fonts Android ships with. The rest are open-source families (all SIL
 * Open Font License) bundled as files in assets/fonts/; if a file is missing the card falls back to Sans.
 * [boldAsset] is a separate bold file; [variable] means one variable font whose weight is set on load.
 */
enum class FlexFont(
    val label: String,
    val asset: String? = null,
    val boldAsset: String? = null,
    val variable: Boolean = false
) {
    SANS("Sans"),
    CONDENSED("Condensed"),
    SERIF("Serif"),
    MONO("Mono"),
    HEAVY("Heavy"),
    LIGHT("Light"),
    BEBAS("Bebas Neue", asset = "fonts/BebasNeue-Regular.ttf"),
    ANTON("Anton", asset = "fonts/Anton-Regular.ttf"),
    ARCHIVO_BLACK("Archivo Black", asset = "fonts/ArchivoBlack-Regular.ttf"),
    SPACE_MONO("Space Mono", asset = "fonts/SpaceMono-Regular.ttf", boldAsset = "fonts/SpaceMono-Bold.ttf"),
    PLAYFAIR("Playfair Display", asset = "fonts/PlayfairDisplay-Variable.ttf", variable = true),
    DM_SERIF("DM Serif Display", asset = "fonts/DMSerifDisplay-Regular.ttf");
}

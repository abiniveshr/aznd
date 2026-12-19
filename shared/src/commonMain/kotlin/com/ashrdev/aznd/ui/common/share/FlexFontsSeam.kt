package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable
import com.ashrdev.aznd.platform.AppServices
import kotlin.concurrent.Volatile

/** What the Flex painter needs from the running app, without a screen handing it over (Android: set from a context; desktop: from the app's services). */
object FlexEnv {
    @Volatile
    var services: AppServices? = null

    /** Android: the full start-up of the decor store (set when Flex attaches to the app); null where [com.ashrdev.aznd.ui.decor.DecorStore] needs only its settings. */
    @Volatile
    var ensureDecor: (() -> Unit)? = null
}

/** Makes sure [FlexEnv] and the font loader are set up for the platform (Android: from the UI context). Call from composition before cards are drawn. */
@Composable
expect fun rememberFlexEnv()

/** The typefaces of [FlexFont]: the system faces and the bundled files, loaded once and kept. */
expect object FlexFonts {
    /** [font]'s typeface ([bold] or regular), kept; a bundled file that fails to load falls back to Sans. */
    internal fun face(font: FlexFont, bold: Boolean): FlexTypeface

    /** The typeface of a bundled font file ([bold] or regular), or null when [font] has none or it cannot be loaded. */
    internal fun load(font: FlexFont, bold: Boolean): FlexTypeface?
}

/** The typeface of this font ([bold] or regular); a bundled file that fails to load falls back to Sans. */
fun FlexFont.face(bold: Boolean): FlexTypeface = FlexFonts.face(this, bold)

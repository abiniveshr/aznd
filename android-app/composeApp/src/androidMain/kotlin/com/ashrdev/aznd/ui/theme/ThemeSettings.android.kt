package com.ashrdev.aznd.ui.theme

import android.content.Context
import com.ashrdev.aznd.platform.settingsFactory
import com.ashrdev.aznd.ui.common.share.FlexFonts
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.init

/** Starts the theme store with the shared bakes (AppThemeBakes) and decor store. */
fun ThemeStore.init(context: Context) {
    FlexFonts.attach(context)
    init(context.settingsFactory, androidThemeBakes(context)) { DecorStore.init(context) }
}

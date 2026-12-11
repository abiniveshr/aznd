package com.ashrdev.aznd.ui.decor

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Keeps read access to a picked image across restarts. */
object DecorStoreContext {
    internal var ctx: Context? = null
    fun persist(uri: Uri) {
        ctx?.contentResolver?.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

package com.ashrdev.aznd.ui.common.share

import android.net.Uri

actual fun encodeUriComponent(s: String): String = Uri.encode(s)

package com.ashrdev.aznd.ui.common.share

import java.net.URLEncoder

// Desktop: P5 (same escaping as android.net.Uri.encode: a space is %20, not +; Uri leaves !*'() unescaped).
actual fun encodeUriComponent(s: String): String =
    URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("%21", "!").replace("%27", "'").replace("%28", "(").replace("%29", ")").replace("%2A", "*").replace("%7E", "~")

package com.ashrdev.aznd.ui.common.share

/** Same escaping as android.net.Uri.encode: UTF-8 bytes as %XX except letters, digits and `_-!.~'()*`; a space is %20, not +. */
actual fun encodeUriComponent(s: String): String {
    val out = StringBuilder()
    for (b in s.encodeToByteArray()) {
        val v = b.toInt() and 0xFF
        val c = v.toChar()
        if ((c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') || c in "_-!.~'()*") out.append(c)
        else out.append('%').append("0123456789ABCDEF"[v shr 4]).append("0123456789ABCDEF"[v and 0xF])
    }
    return out.toString()
}

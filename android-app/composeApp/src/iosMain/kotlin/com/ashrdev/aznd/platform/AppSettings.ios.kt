package com.ashrdev.aznd.platform

import com.ashrdev.aznd.platform.json.JSONArray
import com.russhwolf.settings.NSUserDefaultsSettings
import com.russhwolf.settings.Settings
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import platform.Foundation.NSUserDefaults

/** One NSUserDefaults suite per store ("aznd.<name>"), so stores stay apart like the SharedPreferences files on Android. */
class IosSettingsFactory : SettingsFactory {
    private val lock = SynchronizedObject()
    private val open = HashMap<String, Settings>()

    override fun open(name: String): Settings = synchronized(lock) {
        open.getOrPut(name) { NSUserDefaultsSettings(NSUserDefaults(suiteName = "aznd.$name")) }
    }
}

// String sets are stored as a JSON array string under the same key (as on desktop).
actual fun Settings.getStringSet(key: String, defaultValue: Set<String>): Set<String> {
    val raw = getStringOrNull(key) ?: return defaultValue
    return runCatching { JSONArray(raw).let { a -> (0 until a.length()).mapTo(LinkedHashSet()) { a.getString(it) } } }
        .getOrDefault(defaultValue)
}

actual fun Settings.putStringSet(key: String, value: Set<String>) {
    putString(key, JSONArray(value.toList()).toString())
}

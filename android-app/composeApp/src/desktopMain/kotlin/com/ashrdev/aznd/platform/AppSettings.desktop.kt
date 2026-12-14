package com.ashrdev.aznd.platform

import com.ashrdev.aznd.platform.json.JSONArray
import com.russhwolf.settings.PropertiesSettings
import com.russhwolf.settings.Settings
import java.io.File
import java.util.Properties

/**
 * One properties file per store under ~/.config/aznd (XDG config home), written after every change. (java.util.prefs
 * was not used: it caps values at 8 KB and saved themes are larger.)
 */
class DesktopSettingsFactory(private val dir: File = xdgConfigDir()) : SettingsFactory {
    private val open = HashMap<String, Settings>()

    @Synchronized
    override fun open(name: String): Settings = open.getOrPut(name) {
        val file = File(dir, "$name.properties")
        val props = Properties()
        if (file.isFile) file.inputStream().use { props.load(it) }
        PropertiesSettings(props) { p ->
            synchronized(p) {
                dir.mkdirs()
                val tmp = File(dir, "$name.properties.tmp")
                tmp.outputStream().use { p.store(it, null) }
                tmp.renameTo(file)
            }
        }
    }
}

private fun xdgConfigDir(): File {
    val base = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: File(System.getProperty("user.home"), ".config").path
    return File(base, "aznd")
}

// String sets are stored as a JSON array string under the same key.
actual fun Settings.getStringSet(key: String, defaultValue: Set<String>): Set<String> {
    val raw = getStringOrNull(key) ?: return defaultValue
    return runCatching { JSONArray(raw).let { a -> (0 until a.length()).mapTo(LinkedHashSet()) { a.getString(it) } } }
        .getOrDefault(defaultValue)
}

actual fun Settings.putStringSet(key: String, value: Set<String>) {
    putString(key, JSONArray(value.toList()).toString())
}

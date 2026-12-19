package com.ashrdev.aznd.platform

import com.russhwolf.settings.Settings

/**
 * Opens a named key-value store. On Android the name is the SharedPreferences file name, so the
 * existing files and keys are read as before (no migration). Desktop uses java.util.prefs nodes,
 * iOS NSUserDefaults suites.
 */
fun interface SettingsFactory {
    fun open(name: String): Settings
}

/** A string set stored under [key] (SharedPreferences getStringSet on Android). */
expect fun Settings.getStringSet(key: String, defaultValue: Set<String>): Set<String>

/** Stores a string set under [key] (SharedPreferences putStringSet on Android). */
expect fun Settings.putStringSet(key: String, value: Set<String>)

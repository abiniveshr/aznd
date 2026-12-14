package com.ashrdev.aznd.platform

import android.content.Context
import android.content.SharedPreferences
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings

/** SharedPreferences-backed stores: same files (MODE_PRIVATE) and keys as before; writes use apply(). */
class AndroidSettingsFactory(context: Context) : SettingsFactory {
    private val app = context.applicationContext
    override fun open(name: String): Settings =
        PrefsSettings(app.getSharedPreferences(name, Context.MODE_PRIVATE))
}

/** multiplatform-settings over SharedPreferences, keeping the file at hand for string sets. */
private class PrefsSettings(val prefs: SharedPreferences) : Settings by SharedPreferencesSettings(prefs, commit = false)

/** The settings factory for this app's Android context. */
val Context.settingsFactory: SettingsFactory get() = AndroidSettingsFactory(this)

private fun Settings.prefs(): SharedPreferences = (this as PrefsSettings).prefs

actual fun Settings.getStringSet(key: String, defaultValue: Set<String>): Set<String> =
    prefs().getStringSet(key, defaultValue) ?: defaultValue

actual fun Settings.putStringSet(key: String, value: Set<String>) {
    prefs().edit().putStringSet(key, value).apply()
}

package com.ashrdev.aznd.ui.navigation

import androidx.savedstate.SavedState
import androidx.savedstate.read

// Typed reads of a back-stack entry's arguments (the common SavedState has no getLong/getInt/getString members).
// Null when there are no arguments or the key is absent.

fun SavedState?.longArg(key: String): Long? = this?.read { getLongOrNull(key) }

fun SavedState?.intArg(key: String): Int? = this?.read { getIntOrNull(key) }

fun SavedState?.stringArg(key: String): String? = this?.read { getStringOrNull(key) }

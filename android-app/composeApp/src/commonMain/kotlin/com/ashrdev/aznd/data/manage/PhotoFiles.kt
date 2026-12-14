package com.ashrdev.aznd.data.manage

import com.ashrdev.aznd.platform.AppFiles

/**
 * Deletes the app's own photo files (the ones inside its photo folders under [AppFiles.dataDir]) when the data that
 * pointed at them is deleted. Anything outside those folders is left alone.
 */
expect class PhotoFiles(files: AppFiles) {
    /** Deletes the file at the absolute [path], when it sits directly in one of the photo folders. */
    fun deletePath(path: String?)

    /** Deletes the photo files the stored uri strings name (by file name, in any of the photo folders). */
    fun delete(uris: Collection<String?>)
}
